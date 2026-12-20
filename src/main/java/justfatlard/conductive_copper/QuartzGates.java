package justfatlard.conductive_copper;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Function;

/**
 * A quartz pillar set in a copper line is a gate, an analog transistor: the line runs in at one
 * end and out at the other, and the strongest signal on its four sides decides how much passes,
 * main times side over fifteen. It passes both ways, as a transistor's two ends are built alike
 * and the circuit decides which is which; a lightning-rod diode after it, in the line, makes it one
 * way. It never makes a signal stronger, so no loop of gates can feed itself up.
 *
 * <p>Each end gives the conductor beyond it the scaled signal read at the other end, read without
 * the gate's own output, so it is a source between two separate lines, not a conductor; and it is
 * stepped every redstone tick, as a repeater is, so a chain of gates settles a redstone tick a
 * gate. Gates are found when a pillar or a conductor at its end is placed and when a chunk loads,
 * keeping only pillars with a conductor at an end, since quartz pillars are common in builds; one
 * at a chunk's edge is kept until the chunk beside it loads and it can be judged. Each goes with
 * its chunk.
 */
public final class QuartzGates {
	private QuartzGates() {}

	/** A gate's control and what each end gives out: [0] at the negative end, [1] at the positive. */
	private static final class Gate {
		int control;
		final int[] out = new int[2];
	}

	private static final Map<Level, Map<BlockPos, Gate>> KNOWN = new WeakHashMap<>();
	/** Ticks between steps: one redstone tick, a repeater's shortest delay. */
	private static final int STEP = 2;
	private static final ThreadLocal<BlockPos> READING = new ThreadLocal<>();

	private static Map<BlockPos, Gate> known(Level level) {
		return KNOWN.computeIfAbsent(level, l -> new HashMap<>());
	}

	public static boolean isGate(BlockState state) {
		return state.is(Blocks.QUARTZ_PILLAR);
	}

	private static Direction[] ends(BlockState state) {
		Direction.Axis axis = state.getValue(RotatedPillarBlock.AXIS);
		return new Direction[] {Direction.fromAxisAndDirection(axis, Direction.AxisDirection.NEGATIVE), Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE)};
	}

	private static boolean wired(Level level, BlockPos pos, BlockState state) {
		return wired(pos, state, next -> ConductiveCopper.loaded(level, next) ? level.getBlockState(next) : null);
	}

	private static boolean wired(BlockPos pos, BlockState state, Function<BlockPos, BlockState> read) {
		for (Direction end : ends(state)) {
			BlockState next = read.apply(pos.relative(end));
			if (next != null && ConductiveCopper.isConductor(next)) return true;
		}
		return false;
	}

	public static void placed(Level level, BlockPos pos, BlockState state, BlockState old) {
		if (!(level instanceof ServerLevel)) return;
		if (isGate(state) || isGate(old)) consider(level, pos);
		if (ConductiveCopper.isConductor(state) != ConductiveCopper.isConductor(old)) {
			for (Direction dir : Direction.values()) consider(level, pos.relative(dir));
		}
	}

	private static void consider(Level level, BlockPos pos) {
		if (!ConductiveCopper.loaded(level, pos)) return;
		BlockState state = level.getBlockState(pos);
		Map<BlockPos, Gate> known = known(level);
		if (isGate(state) && wired(level, pos, state)) known.putIfAbsent(pos.immutable(), new Gate());
		else if (known.remove(pos) != null && level instanceof ServerLevel server) wake(server, pos);
	}

	public static void loaded(ServerLevel level, LevelChunk chunk) {
		LevelChunkSection[] sections = chunk.getSections();
		for (int i = 0; i < sections.length; i++) {
			LevelChunkSection section = sections[i];
			if (section.hasOnlyAir() || !section.maybeHas(QuartzGates::isGate)) continue;
			int baseY = chunk.getSectionYFromSectionIndex(i) << 4;
			for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) {
				BlockState state = section.getBlockState(x, y, z);
				if (!isGate(state)) continue;
				BlockPos pos = new BlockPos(chunk.getPos().getMinBlockX() + x, baseY + y, chunk.getPos().getMinBlockZ() + z);
				// One at a chunk's edge waits for the tick to judge it.
				if (ConductiveCopper.atChunkEdge(pos) || wired(pos, state, chunk::getBlockState)) known(level).putIfAbsent(pos, new Gate());
			}
		}
	}

	/** What this conductor takes from a gate it stands at the end of: the strongest such gate's output. */
	public static int at(Level level, BlockPos pos) {
		Map<BlockPos, Gate> known = KNOWN.get(level);
		if (known == null || known.isEmpty()) return 0;
		int best = 0;
		for (Direction dir : Direction.values()) {
			BlockPos at = pos.relative(dir);
			Gate gate = known.get(at);
			if (gate == null || at.equals(READING.get()) || !ConductiveCopper.loaded(level, at)) continue;
			BlockState state = level.getBlockState(at);
			if (!isGate(state) || state.getValue(RotatedPillarBlock.AXIS) != dir.getAxis()) continue;
			// The gate's end facing this conductor is the opposite of the way to the gate.
			best = Math.max(best, gate.out[dir.getOpposite().getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0]);
		}
		return best;
	}

	/** How much this gate lets through, 0 to 15, for Block Tip; -1 if it is not a gate. */
	public static int control(Level level, BlockPos pos) {
		Map<BlockPos, Gate> known = KNOWN.get(level);
		Gate gate = known == null ? null : known.get(pos);
		return gate == null ? -1 : gate.control;
	}

	public static String describe(Level level, BlockPos pos, BlockState state) {
		if (!isGate(state)) return null;
		int control = control(level, pos);
		return control < 0 ? null : "Gate, control " + control + "/15";
	}

	public static void tick(ServerLevel level) {
		Map<BlockPos, Gate> known = KNOWN.get(level);
		if (known == null || known.isEmpty() || level.getGameTime() % STEP != 0) return;
		Map<BlockPos, int[]> next = new HashMap<>();
		// A read here can finish a chunk's load, whose gates join the map: walk a copy.
		for (BlockPos pos : List.copyOf(known.keySet())) {
			Gate gate = known.get(pos);
			if (gate == null) continue;
			// Gone with its chunk; the chunk's load finds it again.
			if (!ConductiveCopper.loaded(level, pos)) {
				known.remove(pos);
				continue;
			}
			BlockState state = level.getBlockState(pos);
			boolean judged = ConductiveCopper.loadedAround(level, pos);
			if (!isGate(state) || (judged && !wired(level, pos, state))) {
				known.remove(pos);
				continue;
			}
			if (!judged) continue;
			Direction[] ends = ends(state);
			READING.set(pos);
			try {
				int control = 0;
				for (Direction side : Direction.values()) {
					if (side.getAxis() != ends[0].getAxis()) control = Math.max(control, Math.min(ConductiveCopper.REDSTONE_MAX, read(level, pos, side)));
				}
				int negative = read(level, pos, ends[0]), positive = read(level, pos, ends[1]);
				gate.control = control;
				next.put(pos, new int[] {positive * control / 15, negative * control / 15});
			} finally {
				READING.remove();
			}
		}
		// Applied after every gate has read, so the order they are stepped in changes nothing.
		for (Map.Entry<BlockPos, int[]> entry : next.entrySet()) {
			Gate gate = known.get(entry.getKey());
			if (gate == null || (gate.out[0] == entry.getValue()[0] && gate.out[1] == entry.getValue()[1])) continue;
			gate.out[0] = entry.getValue()[0];
			gate.out[1] = entry.getValue()[1];
			wake(level, entry.getKey());
		}
	}

	/** The signal reaching the gate from this face: a conductor's, or any redstone power there. */
	private static int read(ServerLevel level, BlockPos pos, Direction face) {
		BlockPos next = pos.relative(face);
		if (!ConductiveCopper.loaded(level, next)) return 0;
		int power = level.getSignal(next, face);
		if (ConductiveCopper.isConductor(level.getBlockState(next))) power = Math.max(power, ConductiveCopper.signalAt(level, next));
		return power;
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
