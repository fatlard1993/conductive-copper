package justfatlard.conductive_copper;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * Copper and iron carry heat from what is hot beside them, and cold from what is cold: lava, a
 * magma block, a lit campfire or fire on one side; packed ice, blue ice or powder snow on the other.
 *
 * <p>A block's temperature is the warmth that reaches it less the cold that does, each fading as it
 * crosses metal: copper is a good conductor of heat and loses one a block, iron a poor one and
 * loses three. Gold, water and redstone carry none. It runs from fifteen below to fifteen above,
 * {@link #WARM} and up melts snow and ice, {@link #HOT} and up burns.
 *
 * <p>Worked out when asked, as a signal is, and remembered for the rest of the tick.
 *
 * <p>Temperature also changes what metal costs a signal: hot metal loses one more a block, cold
 * metal one less, never below nothing. So chilling wins back a stage of weathering, and new copper
 * or gold gains nothing from it: copper is no superconductor.
 */
public final class Heat {
	private Heat() {}

	public static final int WARM = 1;
	public static final int HOT = 8;
	public static final int COLD = -1;

	/** How much joined metal one pass covers; past it, blocks are worked out from their own end. */
	private static final int MAX_WALK = 256;

	/** Copper, of every weathering, loses one a block; iron, in every form, three. */
	public static final int COPPER_LOSS = 1;

	private static final Map<Block, Integer> LOSS = new HashMap<>();

	/** Registers a block that carries heat, losing {@code loss} a block. */
	public static void conducts(Block block, int loss) {
		LOSS.put(block, loss);
	}

	/** What crossing this block costs heat, or -1 if heat does not cross it. */
	public static int loss(BlockState state) {
		return LOSS.getOrDefault(state.getBlock(), -1);
	}

	public static boolean carries(BlockState state) {
		return loss(state) >= 0;
	}

	/** How hot this block is of itself: positive for heat, negative for cold, 0 for neither. */
	public static int source(BlockState state) {
		Block block = state.getBlock();
		if (block == Blocks.LAVA || block == Blocks.LAVA_CAULDRON) return 15;
		if (block == Blocks.FIRE || block == Blocks.SOUL_FIRE) return 12;
		if (block instanceof CampfireBlock && state.getValue(CampfireBlock.LIT)) return 12;
		if (block == Blocks.MAGMA_BLOCK) return 10;
		if (block == Blocks.BLUE_ICE) return -15;
		if (block == Blocks.PACKED_ICE) return -8;
		if (block == Blocks.POWDER_SNOW) return -5;
		return 0;
	}

	/** Warmth a dark block gives in the noon sun: enough to melt snow, never to burn. */
	public static final int SUN = HOT - 1;

	private static final java.util.Set<Block> DARK = java.util.Set.of(Blocks.CONCRETE.black(), Blocks.BLACKSTONE, Blocks.POLISHED_BLACKSTONE, Blocks.COAL_BLOCK);

	/** As {@link #source(BlockState)}, and a dark block under open sky on a clear day is warm, the more so the higher the sun. */
	public static int source(Level level, BlockPos pos, BlockState state) {
		int own = source(state);
		if (own != 0 || !DARK.contains(state.getBlock())) return own;
		// The height map, as rain goes by, not the sky light, which catches up a little after a roof goes on.
		boolean open = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) <= pos.getY() + 1;
		return open ? Sun.warmth(level) : 0;
	}

	private static final ThreadLocal<Cache> CACHE = ThreadLocal.withInitial(Cache::new);

	private static final class Cache {
		final Map<BlockPos, Integer> known = new HashMap<>();
		WeakReference<Level> level = new WeakReference<>(null);
		long tick = -1;

		Map<BlockPos, Integer> scopedTo(Level world) {
			long now = world.getGameTime();
			if (level.get() != world || tick != now) {
				known.clear();
				level = new WeakReference<>(world);
				tick = now;
			}
			return known;
		}
	}

	public static void forgetCached() {
		CACHE.get().known.clear();
	}

	/** This block's temperature, or 0 if it carries no heat. */
	public static int at(Level level, BlockPos pos) {
		if (!ConductiveCopper.loaded(level, pos)) return 0;
		if (!carries(level.getBlockState(pos)) || Quench.isQuenched(level, pos)) return 0;

		Map<BlockPos, Integer> cache = CACHE.get().scopedTo(level);
		Integer known = cache.get(pos);
		if (known != null) return known;

		settle(level, pos, cache);
		return cache.getOrDefault(pos, 0);
	}

	private record Seed(BlockPos pos, int value) {}

	/**
	 * Works out the temperature of every block of metal joined to this one, in one pass, and caches
	 * them all: the connected metal first, then warmth and cold spread out from where they touch it,
	 * each losing what the block it leaves costs. A signal walk asking block by block then pays for
	 * one pass a tick, not one per block.
	 */
	private static void settle(Level level, BlockPos start, Map<BlockPos, Integer> cache) {
		Map<BlockPos, Integer> losses = new HashMap<>();
		Map<BlockPos, List<Seed>> links = new HashMap<>();
		Map<BlockPos, Integer> warmSeeds = new HashMap<>(), coldSeeds = new HashMap<>();
		ArrayDeque<BlockPos> frontier = new ArrayDeque<>();
		BlockPos first = start.immutable();
		losses.put(first, loss(level.getBlockState(first)));
		frontier.add(first);

		while (!frontier.isEmpty()) {
			BlockPos node = frontier.poll();
			int overload = Overloads.at(level, node);
			if (overload > 0) warmSeeds.merge(node, overload, Math::max);
			int induction = Coils.warmth(level, node);
			if (induction > 0) warmSeeds.merge(node, induction, Math::max);
			for (Direction dir : Direction.values()) {
				BlockPos next = node.relative(dir);
				if (losses.containsKey(next) || !ConductiveCopper.loaded(level, next)) continue;
				BlockState state = level.getBlockState(next);

				int source = source(level, next, state);
				if (DARK.contains(state.getBlock())) Sun.besideDark(level, node);
				if (source > 0) warmSeeds.merge(node, source, Math::max);
				else if (source < 0) coldSeeds.merge(node, -source, Math::max);

				// Through a miniature's metal core, to the metal past it, as if the two touched.
				if (justfatlard.conductive_copper.integration.Miniatures.is(state)) {
					for (var exit : justfatlard.conductive_copper.integration.Miniatures.heatExits(level, next, dir.getOpposite())) {
						BlockPos beyond = exit.beyond();
						if (beyond.equals(node) || !ConductiveCopper.loaded(level, beyond)) continue;
						int far = loss(level.getBlockState(beyond));
						if (far < 0 || Quench.isQuenched(level, beyond)) continue;
						links.computeIfAbsent(node, k -> new ArrayList<>()).add(new Seed(beyond, exit.cost()));
						links.computeIfAbsent(beyond, k -> new ArrayList<>()).add(new Seed(node, exit.cost()));
						if (losses.containsKey(beyond) || losses.size() >= MAX_WALK) continue;
						losses.put(beyond, far);
						frontier.add(beyond);
					}
					continue;
				}

				int loss = loss(state);
				if (loss < 0 || losses.size() >= MAX_WALK || Quench.isQuenched(level, next)) continue;
				losses.put(next, loss);
				frontier.add(next);
			}
		}

		Map<BlockPos, Integer> warmth = spread(warmSeeds, losses, links), cold = spread(coldSeeds, losses, links);
		for (BlockPos node : losses.keySet()) {
			cache.put(node, warmth.getOrDefault(node, 0) - cold.getOrDefault(node, 0));
		}
	}

	/** The highest value reaching each block, where stepping off a block costs that block's loss. */
	private static Map<BlockPos, Integer> spread(Map<BlockPos, Integer> seeds, Map<BlockPos, Integer> losses, Map<BlockPos, List<Seed>> links) {
		Map<BlockPos, Integer> best = new HashMap<>(seeds);
		PriorityQueue<Seed> queue = new PriorityQueue<>((a, b) -> Integer.compare(b.value(), a.value()));
		seeds.forEach((pos, value) -> queue.add(new Seed(pos, value)));

		while (!queue.isEmpty()) {
			Seed seed = queue.poll();
			if (seed.value() < best.getOrDefault(seed.pos(), 0)) continue;
			int onward = seed.value() - losses.get(seed.pos());
			if (onward <= 0) continue;
			for (Direction dir : Direction.values()) {
				BlockPos next = seed.pos().relative(dir);
				if (!losses.containsKey(next) || onward <= best.getOrDefault(next, 0)) continue;
				best.put(next, onward);
				queue.add(new Seed(next, onward));
			}
			for (Seed link : links.getOrDefault(seed.pos(), List.of())) {
				int across = onward - link.value();
				if (across <= 0 || across <= best.getOrDefault(link.pos(), 0)) continue;
				best.put(link.pos(), across);
				queue.add(new Seed(link.pos(), across));
			}
		}
		return best;
	}

	/** The warmest metal touching this block, or 0: what a block of snow or ice beside it feels. */
	public static int beside(Level level, BlockPos pos) {
		int warmest = 0;
		for (Direction dir : Direction.values()) {
			BlockPos next = pos.relative(dir);
			if (!ConductiveCopper.loaded(level, next) || !carries(level.getBlockState(next))) continue;
			warmest = Math.max(warmest, at(level, next));
		}
		return warmest;
	}

	/** The coldest metal touching this block, as a positive number, or 0. */
	public static int coldBeside(Level level, BlockPos pos) {
		int coldest = 0;
		for (Direction dir : Direction.values()) {
			BlockPos next = pos.relative(dir);
			if (!ConductiveCopper.loaded(level, next) || !carries(level.getBlockState(next))) continue;
			coldest = Math.max(coldest, -at(level, next));
		}
		return coldest;
	}

	/** A conductor's signal loss, given its temperature. */
	public static int adjust(int resistance, int temperature) {
		if (temperature >= HOT) return resistance + 1;
		if (temperature <= -HOT) return Math.max(0, resistance - 1);
		return resistance;
	}

	public static String describe(int temperature) {
		if (temperature >= HOT) return "Hot";
		if (temperature >= WARM) return "Warm";
		if (temperature <= -HOT) return "Freezing";
		if (temperature <= COLD) return "Cold";
		return null;
	}
}
