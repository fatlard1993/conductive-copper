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

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Function;

/**
 * Cinnabar is mercury ore, and mercury swells with heat: a cinnabar block touching metal that
 * reads Hot, {@link Heat#HOT} or more, switches on and gives the copper touching it full strength,
 * and switches off when the metal cools below it. The setting is where it sits: further along the
 * metal from the fire, the fire has to be hotter to reach Hot there.
 *
 * <p>Cinnabar is found when it or metal beside it is placed and when a chunk loads, keeping only
 * blocks that touch metal, since cinnabar is common in the sulfur caves and almost none of it does;
 * one at a chunk's edge is kept until the chunk beside it loads and it can be judged. Each goes
 * with its chunk.
 */
public final class Thermostats {
	private Thermostats() {}

	public static final int CHECK = 10;

	/** Every cinnabar block touching metal, and whether it is on. */
	private static final Map<Level, Map<BlockPos, Boolean>> KNOWN = new WeakHashMap<>();

	private static Map<BlockPos, Boolean> known(Level level) {
		return KNOWN.computeIfAbsent(level, l -> new HashMap<>());
	}

	public static boolean isThermostat(BlockState state) {
		return state.is(Blocks.CINNABAR);
	}

	private static boolean touchesMetal(Level level, BlockPos pos) {
		return touchesMetal(pos, next -> ConductiveCopper.loaded(level, next) ? level.getBlockState(next) : null);
	}

	private static boolean touchesMetal(BlockPos pos, Function<BlockPos, BlockState> read) {
		for (Direction dir : Direction.values()) {
			BlockState next = read.apply(pos.relative(dir));
			if (next != null && Heat.carries(next)) return true;
		}
		return false;
	}

	public static void placed(Level level, BlockPos pos, BlockState state, BlockState old) {
		if (!(level instanceof ServerLevel)) return;
		if (isThermostat(state) || isThermostat(old)) consider(level, pos);
		if (Heat.carries(state) != Heat.carries(old)) {
			for (Direction dir : Direction.values()) consider(level, pos.relative(dir));
		}
	}

	private static void consider(Level level, BlockPos pos) {
		if (!ConductiveCopper.loaded(level, pos)) return;
		Map<BlockPos, Boolean> known = known(level);
		if (isThermostat(level.getBlockState(pos)) && touchesMetal(level, pos)) known.putIfAbsent(pos.immutable(), false);
		else if (known.remove(pos) != null && level instanceof ServerLevel server) wake(server, pos);
	}

	public static void loaded(ServerLevel level, LevelChunk chunk) {
		LevelChunkSection[] sections = chunk.getSections();
		for (int i = 0; i < sections.length; i++) {
			LevelChunkSection section = sections[i];
			if (section.hasOnlyAir() || !section.maybeHas(Thermostats::isThermostat)) continue;
			int baseY = chunk.getSectionYFromSectionIndex(i) << 4;
			for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) {
				if (!isThermostat(section.getBlockState(x, y, z))) continue;
				BlockPos pos = new BlockPos(chunk.getPos().getMinBlockX() + x, baseY + y, chunk.getPos().getMinBlockZ() + z);
				// One at a chunk's edge waits for the tick to judge it.
				if (ConductiveCopper.atChunkEdge(pos) || touchesMetal(pos, chunk::getBlockState)) known(level).putIfAbsent(pos, false);
			}
		}
	}

	/** Whether this cinnabar block is switched on. */
	public static boolean on(Level level, BlockPos pos) {
		Map<BlockPos, Boolean> known = KNOWN.get(level);
		return known != null && Boolean.TRUE.equals(known.get(pos));
	}

	/** Block Tip's word for a cinnabar block touching metal: whether the thermostat is on; null otherwise. */
	public static String describe(Level level, BlockPos pos, BlockState state) {
		if (!isThermostat(state) || !touchesMetal(level, pos)) return null;
		return on(level, pos) ? "Thermostat, on" : "Thermostat, off";
	}

	/** What this conductor takes from a thermostat touching it: 15 if one is on, else 0. */
	public static int at(Level level, BlockPos pos) {
		Map<BlockPos, Boolean> known = KNOWN.get(level);
		if (known == null || known.isEmpty()) return 0;
		for (Direction dir : Direction.values()) {
			if (Boolean.TRUE.equals(known.get(pos.relative(dir)))) return 15;
		}
		return 0;
	}

	public static void tick(ServerLevel level) {
		Map<BlockPos, Boolean> known = KNOWN.get(level);
		if (known == null || known.isEmpty() || level.getGameTime() % CHECK != 0) return;
		Set<BlockPos> flipped = new HashSet<>();
		// A read here can finish a chunk's load, whose cinnabar joins the map: walk a copy.
		for (BlockPos pos : List.copyOf(known.keySet())) {
			Boolean was = known.get(pos);
			if (was == null) continue;
			// Gone with its chunk; the chunk's load finds it again.
			if (!ConductiveCopper.loaded(level, pos)) {
				known.remove(pos);
				continue;
			}
			boolean judged = ConductiveCopper.loadedAround(level, pos);
			if (!isThermostat(level.getBlockState(pos)) || (judged && !touchesMetal(level, pos))) {
				if (was) flipped.add(pos);
				known.remove(pos);
				continue;
			}
			if (!judged) continue;
			boolean hot = false;
			for (Direction dir : Direction.values()) hot |= Heat.at(level, pos.relative(dir)) >= Heat.HOT;
			if (hot != was) {
				known.put(pos, hot);
				flipped.add(pos);
			}
		}
		for (BlockPos pos : flipped) {
			if (on(level, pos)) {
				level.sendParticles(ParticleTypes.ELECTRIC_SPARK, pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5, 4, 0.3, 0.05, 0.3, 0.05);
				level.playSound(null, pos, SoundEvents.COPPER_BULB_TURN_ON, SoundSource.BLOCKS, 0.5f, 1.4f);
			}
			wake(level, pos);
		}
	}

	private static void wake(ServerLevel level, BlockPos pos) {
		QuietNetworks.forget(level);
		ConductiveCopper.clearSignalCache();
		for (Direction dir : Direction.values()) {
			BlockPos next = pos.relative(dir);
			if (ConductiveCopper.loaded(level, next) && ConductiveCopper.isConductor(level.getBlockState(next))) NetworkWake.wake(level, next);
		}
	}
}
