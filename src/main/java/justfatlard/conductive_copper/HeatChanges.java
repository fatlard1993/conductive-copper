package justfatlard.conductive_copper;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * A change in heat changes what a line costs a signal, and a line reached only through metal that
 * carries no signal, an iron block, hears no neighbour update from it. So a heat source or a piece
 * of heat-carrying metal appearing or going, or a block quenched or warming again, wakes every
 * signal line its metal joins, once each, at the end of the tick.
 */
public final class HeatChanges {
	private HeatChanges() {}

	private static final int MAX_REACH = 256;
	private static final Map<Level, List<BlockPos>> CHANGED = new WeakHashMap<>();

	public static void placed(Level level, BlockPos pos, BlockState state, BlockState old) {
		if (level.isClientSide()) return;
		if (Heat.source(state) == Heat.source(old) && Heat.carries(state) == Heat.carries(old)) return;
		changed(level, pos);
	}

	public static void changed(Level level, BlockPos pos) {
		Heat.forgetCached();
		synchronized (CHANGED) {
			CHANGED.computeIfAbsent(level, l -> new ArrayList<>()).add(pos.immutable());
		}
	}

	public static void tick(ServerLevel level) {
		List<BlockPos> changed;
		synchronized (CHANGED) {
			changed = CHANGED.remove(level);
		}
		if (changed == null) return;

		Heat.forgetCached();
		Set<BlockPos> metal = new HashSet<>(), woken = new HashSet<>();
		ArrayDeque<BlockPos> frontier = new ArrayDeque<>();
		for (BlockPos pos : changed) {
			frontier.add(pos);
			metal.add(pos);
		}
		while (!frontier.isEmpty() && metal.size() < MAX_REACH) {
			BlockPos node = frontier.poll();
			for (Direction dir : Direction.values()) {
				BlockPos next = node.relative(dir);
				if (metal.contains(next) || !ConductiveCopper.loaded(level, next)) continue;
				if (!Heat.carries(level.getBlockState(next))) continue;
				metal.add(next);
				frontier.add(next);
			}
		}

		for (BlockPos pos : metal) {
			if (woken.contains(pos) || !ConductiveCopper.isConductor(level.getBlockState(pos))) continue;
			markLine(level, pos, woken);
			QuietNetworks.forget(level);
			NetworkWake.wake(level, pos);
		}
	}

	/** Every signal conductor joined to this one, so one wake serves the whole line. */
	private static void markLine(ServerLevel level, BlockPos start, Set<BlockPos> woken) {
		ArrayDeque<BlockPos> frontier = new ArrayDeque<>();
		woken.add(start);
		frontier.add(start);
		while (!frontier.isEmpty() && woken.size() < MAX_REACH) {
			BlockPos node = frontier.poll();
			for (Direction dir : Direction.values()) {
				BlockPos next = node.relative(dir);
				if (woken.contains(next) || !ConductiveCopper.loaded(level, next)) continue;
				if (!ConductiveCopper.isConductor(level.getBlockState(next))) continue;
				woken.add(next);
				frontier.add(next);
			}
		}
	}
}
