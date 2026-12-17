package justfatlard.conductive_copper;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * A galvanic cell, built rather than crafted: a still water source touching potent sulfur, which
 * makes it acid, with copper and an iron chain both dipped in it. The copper it touches carries a
 * weak, steady signal, {@link #STRENGTH}, for as long as there is iron to eat: the cell uses up one
 * chain touching its water about once an in-game day, at random, and is spent when the last is gone.
 *
 * <p>Found again from the blocks whenever one beside a cell changes, and when a chunk loads, where
 * only sections the game already knows hold potent sulfur are looked through.
 */
public final class Cells {
	private Cells() {}

	public static final int STRENGTH = 4;
	public static final int DAY = 24000;
	private static final int CHECK = 100;

	private static final class World {
		final Set<BlockPos> cells = new HashSet<>();
		final Map<BlockPos, Integer> electrodes = new HashMap<>();
		final Set<BlockPos> dirty = new HashSet<>();
	}

	private static final Map<Level, World> WORLDS = new WeakHashMap<>();

	private static World world(ServerLevel level) {
		return WORLDS.computeIfAbsent(level, l -> new World());
	}

	/** The signal this block carries as a cell's copper, or 0. Server only: one lookup. */
	public static int at(Level level, BlockPos pos) {
		if (level.isClientSide() || !(level instanceof ServerLevel server)) return 0;
		World w = WORLDS.get(server);
		if (w == null || w.electrodes.isEmpty()) return 0;
		return w.electrodes.getOrDefault(pos, 0);
	}

	/** What Block Tip shows on a cell's copper: "Galvanic cell 4/15", or null. */
	public static String describe(Level level, BlockPos pos) {
		int strength = at(level, pos);
		return strength > 0 ? "Galvanic cell " + strength + "/15" : null;
	}

	public static boolean isCopper(BlockState state) {
		return ConductiveCopper.isConductor(state) && !ConductiveCopper.isWater(state) && Heat.loss(state) == Heat.COPPER_LOSS;
	}

	private static boolean matters(BlockState state) {
		return state.is(Blocks.IRON_CHAIN) || state.is(Blocks.POTENT_SULFUR) || ConductiveCopper.isWater(state) || isCopper(state);
	}

	public static void placed(Level level, BlockPos pos, BlockState state, BlockState old) {
		if (!(level instanceof ServerLevel server)) return;
		if (matters(state) || matters(old)) world(server).dirty.add(pos.immutable());
	}

	public static void loaded(ServerLevel level, LevelChunk chunk) {
		LevelChunkSection[] sections = chunk.getSections();
		for (int i = 0; i < sections.length; i++) {
			LevelChunkSection section = sections[i];
			if (section.hasOnlyAir() || !section.maybeHas(state -> state.is(Blocks.POTENT_SULFUR))) continue;
			int baseY = chunk.getSectionYFromSectionIndex(i) << 4;
			for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) {
				if (section.getBlockState(x, y, z).is(Blocks.POTENT_SULFUR)) {
					world(level).dirty.add(new BlockPos(chunk.getPos().getMinBlockX() + x, baseY + y, chunk.getPos().getMinBlockZ() + z));
				}
			}
		}
	}

	/** Whether this is a cell's water: still, acid, with copper and iron both in it. */
	static boolean isCell(Level level, BlockPos water) {
		if (!ConductiveCopper.loaded(level, water)) return false;
		BlockState state = level.getBlockState(water);
		if (!ConductiveCopper.isWater(state) || !state.getFluidState().isSource()) return false;
		boolean sulfur = false, copper = false, iron = false;
		for (Direction dir : Direction.values()) {
			BlockPos next = water.relative(dir);
			if (!ConductiveCopper.loaded(level, next)) continue;
			BlockState beside = level.getBlockState(next);
			sulfur |= beside.is(Blocks.POTENT_SULFUR);
			iron |= beside.is(Blocks.IRON_CHAIN);
			copper |= isCopper(beside);
		}
		return sulfur && copper && iron;
	}

	public static void tick(ServerLevel level) {
		World w = world(level);
		if (!w.dirty.isEmpty()) rebuild(level, w);
		if (w.cells.isEmpty() || level.getGameTime() % CHECK != 0) return;

		for (BlockPos water : new ArrayList<>(w.cells)) {
			// Gone with its chunk: the rebuild lets it go, and the chunk's load finds it again.
			if (!ConductiveCopper.loaded(level, water)) {
				w.dirty.add(water);
				continue;
			}
			if (level.getRandom().nextInt(DAY / CHECK) == 0) useIron(level, water);
		}
	}

	/** The cell eats one of the iron chains dipped in it. */
	public static void useIron(ServerLevel level, BlockPos water) {
		for (Direction dir : Direction.values()) {
			BlockPos next = water.relative(dir);
			if (!ConductiveCopper.loaded(level, next) || !level.getBlockState(next).is(Blocks.IRON_CHAIN)) continue;
			level.removeBlock(next, false);
			level.sendParticles(ParticleTypes.BUBBLE_POP, next.getX() + 0.5, next.getY() + 0.5, next.getZ() + 0.5, 10, 0.3, 0.3, 0.3, 0.02);
			level.playSound(null, next, SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, SoundSource.BLOCKS, 1.0f, 0.8f);
			return;
		}
	}

	private static void rebuild(ServerLevel level, World w) {
		Set<BlockPos> candidates = new HashSet<>();
		for (BlockPos pos : w.dirty) {
			candidates.add(pos);
			for (Direction dir : Direction.values()) {
				BlockPos next = pos.relative(dir);
				candidates.add(next);
				for (Direction again : Direction.values()) candidates.add(next.relative(again));
			}
		}
		w.dirty.clear();

		boolean changed = false;
		for (BlockPos water : candidates) {
			boolean is = isCell(level, water), was = w.cells.contains(water);
			if (is && !was) w.cells.add(water.immutable());
			if (!is && was) w.cells.remove(water);
			changed |= is != was;
		}
		if (!changed) return;

		Set<BlockPos> before = new HashSet<>(w.electrodes.keySet());
		w.electrodes.clear();
		for (BlockPos water : w.cells) {
			for (Direction dir : Direction.values()) {
				BlockPos next = water.relative(dir);
				if (ConductiveCopper.loaded(level, next) && isCopper(level.getBlockState(next))) w.electrodes.put(next.immutable(), STRENGTH);
			}
		}
		List<BlockPos> touched = new ArrayList<>(before);
		touched.addAll(w.electrodes.keySet());
		QuietNetworks.forget(level);
		for (BlockPos pos : touched) {
			if (before.contains(pos) != w.electrodes.containsKey(pos)) NetworkWake.wake(level, pos);
		}
	}
}
