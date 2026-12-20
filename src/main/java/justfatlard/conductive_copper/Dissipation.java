package justfatlard.conductive_copper;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * High voltage spends as heat what nothing past the metal can take. Redstone is handed 15 at most,
 * so metal carrying more to a lamp, dust, a door or anything else that listens is heated at that
 * block by the difference; a resistive block a spike crosses, weathered copper or iron, warms by
 * what it takes from the part above 15. Neither lasts past {@link #LENGTH}.
 *
 * <p>A resistor only ever warms, taking three at most, but where a strong spike meets what it
 * powers the metal can turn Hot, and Hot metal sets alight the wood, wool or carpet touching it.
 *
 * <p>Worked out once, as the spike starts, along the lines it reaches while it is still past 15.
 */
public final class Dissipation {
	private Dissipation() {}

	/** How long a spike's heat stays in the metal, in ticks. */
	public static final int LENGTH = 200;

	private record Node(BlockPos pos, int signal) {}

	/** A spike handed by these blocks to the metal beside them, as a coil's ring hands its current. */
	public static void fromWall(ServerLevel level, Collection<BlockPos> wall, int strength) {
		if (strength <= ConductiveCopper.REDSTONE_MAX) return;
		Map<BlockPos, Integer> seeds = new HashMap<>();
		for (BlockPos pos : wall) {
			for (Direction dir : Direction.values()) {
				BlockPos next = pos.relative(dir);
				if (wall.contains(next) || !ConductiveCopper.loaded(level, next)) continue;
				BlockState state = level.getBlockState(next);
				if (!ConductiveCopper.isConductor(state, dir.getOpposite()) || Coils.of(level, next) != null) continue;
				seeds.merge(next.immutable(), strength, Math::max);
			}
		}
		spend(level, seeds, strength);
	}

	/** A spike these blocks of metal carry of their own, as lightning leaves by the rod. */
	public static void fromMetal(ServerLevel level, Collection<BlockPos> metal, int strength) {
		if (strength <= ConductiveCopper.REDSTONE_MAX) return;
		Map<BlockPos, Integer> seeds = new HashMap<>();
		for (BlockPos pos : metal) seeds.merge(pos.immutable(), strength, Math::max);
		spend(level, seeds, strength);
	}

	/** A spike leaving a miniature: the full blocks it reaches, by what the miniature costs on the way. */
	public static void fromExits(ServerLevel level, Map<BlockPos, Integer> costs, int strength) {
		if (strength <= ConductiveCopper.REDSTONE_MAX) return;
		Map<BlockPos, Integer> seeds = new HashMap<>();
		costs.forEach((pos, cost) -> {
			if (strength - cost > ConductiveCopper.REDSTONE_MAX) seeds.merge(pos.immutable(), strength - cost, Math::max);
		});
		spend(level, seeds, strength);
	}

	/** Each seed is a block the spike arrives at, with what arrives; it flows on while past 15. */
	private static void spend(ServerLevel level, Map<BlockPos, Integer> arriving, int strength) {
		Map<BlockPos, Integer> best = new HashMap<>();
		Map<BlockPos, Integer> heat = new HashMap<>();
		PriorityQueue<Node> toVisit = new PriorityQueue<>((a, b) -> Integer.compare(b.signal(), a.signal()));
		arriving.forEach((pos, in) -> toVisit.add(new Node(pos, in)));

		while (!toVisit.isEmpty() && best.size() < ConductiveCopper.MAX_NETWORK_SIZE) {
			Node node = toVisit.poll();
			BlockPos pos = node.pos();
			if (best.containsKey(pos)) continue;
			BlockState state = level.getBlockState(pos);
			int resistance = ConductiveCopper.getResistance(level, pos, state);
			if (resistance == Integer.MAX_VALUE) continue;
			int in = node.signal();
			int here = in - resistance;
			best.put(pos, here);

			if (Heat.carries(state)) {
				// What this block takes from the part redstone could not carry anyway.
				int spent = Math.min(resistance, in - ConductiveCopper.REDSTONE_MAX);
				if (here > ConductiveCopper.REDSTONE_MAX && powersBeyond(level, pos, state)) {
					spent = Math.max(spent, here - ConductiveCopper.REDSTONE_MAX);
				}
				if (spent > 0) heat.put(pos, Math.min(Overloads.HEAT, spent));
			}
			if (here <= ConductiveCopper.REDSTONE_MAX) continue;

			for (Direction dir : Direction.values()) {
				BlockPos next = pos.relative(dir);
				if (best.containsKey(next) || !ConductiveCopper.loaded(level, next)) continue;
				BlockState there = level.getBlockState(next);
				if (!ConductiveCopper.isConductor(state, dir) || !ConductiveCopper.isConductor(there, dir.getOpposite())) continue;
				if (!ConductiveCopper.touches(state, there, dir) || !ConductiveCopper.diodeAllows(there, state, dir.getOpposite())) continue;
				if (Coils.of(level, next) != null) continue;
				toVisit.add(new Node(next.immutable(), here));
			}
		}
		if (heat.isEmpty()) return;
		Overloads.warm(level, heat, LENGTH);
		heat.forEach((pos, h) -> {
			if (h >= Heat.HOT) kindle(level, pos);
		});
	}

	/** Whether this metal hands its signal to something past the metal that listens for it. */
	private static boolean powersBeyond(ServerLevel level, BlockPos pos, BlockState state) {
		for (Direction dir : Direction.values()) {
			if (!ConductiveCopper.emitsOn(state, dir)) continue;
			BlockPos next = pos.relative(dir);
			if (!ConductiveCopper.loaded(level, next)) continue;
			BlockState there = level.getBlockState(next);
			if (there.isAir() || ConductiveCopper.isConductor(there)) continue;
			if (ConductiveCopper.reactsToNeighbours(there)) return true;
		}
		return false;
	}

	/** Hot metal sets alight the wood, wool or carpet touching it: carpet where it lies, the rest on an open side. */
	private static void kindle(ServerLevel level, BlockPos hot) {
		for (Direction dir : Direction.values()) {
			BlockPos fuel = hot.relative(dir);
			if (!ConductiveCopper.loaded(level, fuel)) continue;
			BlockState state = level.getBlockState(fuel);
			if (!state.ignitedByLava()) continue;
			if (state.is(BlockTags.WOOL_CARPETS)) {
				level.setBlockAndUpdate(fuel, BaseFireBlock.getState(level, fuel));
				continue;
			}
			for (Direction side : Direction.values()) {
				BlockPos open = fuel.relative(side);
				if (open.equals(hot) || !level.getBlockState(open).isAir()) continue;
				level.setBlockAndUpdate(open, BaseFireBlock.getState(level, open));
				break;
			}
		}
	}
}
