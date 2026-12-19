package justfatlard.conductive_copper;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.gameevent.GameEvent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Quartz is piezoelectric, and amethyst, a quartz too, shares both of these.
 *
 * <ul>
 *   <li><b>Pressure sensor:</b> a plain quartz block or an amethyst block, squeezed, gives the
 *       copper touching it a short pulse: 15 when a creature steps on it, {@link #LIGHT} when
 *       something lighter does, and 15 when a piston moves it.</li>
 *   <li><b>Clock:</b> a chiseled quartz block or an amethyst block that is powered rings once a
 *       second, every clock in the world on the same beat: a pulse to the copper touching it, and
 *       a vibration a sculk sensor hears at the frequency of the signal powering it.</li>
 * </ul>
 *
 * <p>Clocks are found when one is placed and when a chunk loads, looking only through sections
 * the game already knows hold one of these blocks.
 */
public final class Quartz {
	private Quartz() {}

	public static final int LIGHT = 4;
	public static final int BEAT = 20;

	@SuppressWarnings("unchecked")
	private static final Holder<GameEvent>[] RESONATE = new Holder[] {GameEvent.RESONATE_1, GameEvent.RESONATE_2, GameEvent.RESONATE_3, GameEvent.RESONATE_4, GameEvent.RESONATE_5, GameEvent.RESONATE_6, GameEvent.RESONATE_7, GameEvent.RESONATE_8, GameEvent.RESONATE_9, GameEvent.RESONATE_10, GameEvent.RESONATE_11, GameEvent.RESONATE_12, GameEvent.RESONATE_13, GameEvent.RESONATE_14, GameEvent.RESONATE_15};

	public static boolean isSensor(BlockState state) {
		return state.is(Blocks.QUARTZ_BLOCK) || state.is(Blocks.AMETHYST_BLOCK);
	}

	public static boolean isClock(BlockState state) {
		return state.is(Blocks.CHISELED_QUARTZ_BLOCK) || state.is(Blocks.AMETHYST_BLOCK);
	}

	/** Squeezed: a pulse to every conductor touching it. */
	public static void squeeze(Level level, BlockPos pos, int strength) {
		if (!(level instanceof ServerLevel server)) return;
		boolean any = false;
		for (Direction dir : Direction.values()) {
			BlockPos next = pos.relative(dir);
			if (!ConductiveCopper.loaded(server, next) || !ConductiveCopper.isConductor(server.getBlockState(next))) continue;
			Pulses.fire(server, next, strength);
			any = true;
		}
		if (any) server.sendParticles(ParticleTypes.ELECTRIC_SPARK, pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5, 3, 0.3, 0.02, 0.3, 0.02);
	}

	public static void steppedOn(Level level, BlockPos pos, BlockState state, Entity entity) {
		if (!isSensor(state) || entity.isSteppingCarefully()) return;
		squeeze(level, pos, entity instanceof LivingEntity ? 15 : LIGHT);
	}

	private static final Map<Level, Set<BlockPos>> CLOCKS = new WeakHashMap<>();

	private static Set<BlockPos> clocks(ServerLevel level) {
		return CLOCKS.computeIfAbsent(level, l -> new HashSet<>());
	}

	public static void placed(Level level, BlockPos pos, BlockState state, BlockState old, boolean movedByPiston) {
		if (!(level instanceof ServerLevel server)) return;
		if (isClock(state)) clocks(server).add(pos.immutable());
		else if (isClock(old)) clocks(server).remove(pos);
		if (movedByPiston && isSensor(state)) squeeze(level, pos, 15);
	}

	public static void loaded(ServerLevel level, LevelChunk chunk) {
		LevelChunkSection[] sections = chunk.getSections();
		for (int i = 0; i < sections.length; i++) {
			LevelChunkSection section = sections[i];
			if (section.hasOnlyAir() || !section.maybeHas(Quartz::isClock)) continue;
			int baseY = chunk.getSectionYFromSectionIndex(i) << 4;
			for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) {
				if (isClock(section.getBlockState(x, y, z))) {
					clocks(level).add(new BlockPos(chunk.getPos().getMinBlockX() + x, baseY + y, chunk.getPos().getMinBlockZ() + z));
				}
			}
		}
	}

	public static void tick(ServerLevel level) {
		if (level.getGameTime() % BEAT != 0) return;
		Set<BlockPos> known = CLOCKS.get(level);
		if (known == null || known.isEmpty()) return;
		List<BlockPos> ringing = new ArrayList<>();
		// A read here can finish a chunk's load, whose clocks join the set: walk a copy.
		for (BlockPos pos : List.copyOf(known)) {
			// Gone with its chunk; the chunk's load finds it again.
			if (!ConductiveCopper.loaded(level, pos) || !isClock(level.getBlockState(pos))) known.remove(pos);
			else ringing.add(pos);
		}
		for (BlockPos pos : ringing) {
			int power = level.getBestNeighborSignal(pos);
			if (power <= 0) continue;
			squeeze(level, pos, 15);
			level.gameEvent(RESONATE[power - 1], pos, GameEvent.Context.of(level.getBlockState(pos)));
		}
	}
}
