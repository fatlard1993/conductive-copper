package justfatlard.conductive_copper.integration;

import justfatlard.conductive_copper.ConductiveCopper;
import justfatlard.conductive_copper.NetworkWake;
import justfatlard.conductive_copper.QuietNetworks;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Minicraft's miniatures in a line: a miniature is not a conductor of its own but the copper built
 * inside it. Each face's pins are the conductor cells on that face, and a signal crosses from one
 * face to another along the cheapest path of touching conductor cells, each cell costing its
 * block's resistance shrunk to its size. Two cores that never touch inside are two lines through
 * one block, so a crossover is just copper built that way, and wool around the copper is what
 * keeps the pins to the ends of a wire. A chip's cells are only its look, so it carries nothing.
 *
 * <p>A full conductor beside a face meets every pin on it. Two miniatures face to face meet core
 * to core by the colour of the wool wrapping each, wherever on the face the pins are, so a cable
 * of four cores in four colours carries four signals through any run of miniatures, and a
 * miniature whose cores part to different faces breaks them out again. A lightning rod cell is
 * a diode and an iron chain cell a fuse, which a surge blows by clearing it from the build.
 *
 * <p>The cells are read once per version of the miniature; a miniature placed, broken or rebuilt
 * wakes the lines beside it on the next tick, once its cells are there to read. Heat crosses a
 * core of copper or iron as it would one block of its slowest metal.
 */
public final class Miniatures {
	private Miniatures() {}

	public static final boolean AVAILABLE = FabricLoader.getInstance().isModLoaded("minicraft-justfatlard");
	private static final Identifier ID = Identifier.fromNamespaceAndPath("minicraft-justfatlard", "miniature");
	private static Block block;

	/** A way out of a miniature: the block past the face it leaves by, and what the crossing costs. */
	public record Exit(BlockPos beyond, Direction face, int cost) {}

	/**
	 * One core: the wool colour it is wrapped in, or null, the faces it has pins on, and its
	 * crossing costs, face to face, from the reader's side to the source's: one way through a rod;
	 * whether an iron chain cell in it makes it a fuse; and what heat loses crossing it, -1 for none.
	 */
	public record Core(Block colour, boolean[] pinFaces, boolean fuse, int heat, int[][] cost) {
		boolean pins(Direction face) {
			return pinFaces[face.ordinal()];
		}

		/** What crossing costs, -1 for no way across; joined, any two pinned faces are, for nothing. */
		int crossing(Direction in, Direction out, Mode mode) {
			return switch (mode) {
				case SIGNAL -> cost[in.ordinal()][out.ordinal()];
				case JOINED -> pins(in) && pins(out) ? 0 : -1;
				case HEAT -> pins(in) && pins(out) ? heat : -1;
			};
		}
	}

	private enum Mode { SIGNAL, JOINED, HEAT }

	private record Table(long version, List<Core> cores) {}

	/** Past this many cores walked through, a run of miniatures is cut short. */
	private static final int MAX_CORES = 256;

	private static final Map<Level, Map<BlockPos, Table>> TABLES = new WeakHashMap<>();
	private static final Map<Level, Set<BlockPos>> PENDING = new WeakHashMap<>();
	private static final Map<Level, Map<BlockPos, Long>> KNOWN = new WeakHashMap<>();
	private static final int WATCH = 20;

	public static boolean is(BlockState state) {
		if (!AVAILABLE) return false;
		if (block == null) block = BuiltInRegistries.BLOCK.getValue(ID);
		return state.is(block);
	}

	/**
	 * Where the signal walk entering this miniature by face {@code in} from a full block comes out,
	 * and at what cost: the full blocks past the faces its cores reach, through any run of
	 * miniatures after it, core meeting core by colour, a rod cell letting it only one way.
	 */
	public static List<Exit> exits(Level level, BlockPos pos, Direction in) {
		return exits(level, pos, in, Mode.SIGNAL);
	}

	/** Where heat entering by this face comes out, and what it loses on the way. */
	public static List<Exit> heatExits(Level level, BlockPos pos, Direction in) {
		return exits(level, pos, in, Mode.HEAT);
	}

	/** Every full block joined to this face through the run of miniatures, whichever way a rod points. */
	public static List<Exit> joined(Level level, BlockPos pos, Direction in) {
		return exits(level, pos, in, Mode.JOINED);
	}

	private static List<Exit> exits(Level level, BlockPos pos, Direction in, Mode mode) {
		record Visit(BlockPos pos, int core) {}
		record Step(BlockPos pos, int core, Direction in, int cost) {}
		List<Exit> exits = new ArrayList<>(2);
		Map<Visit, Integer> best = new HashMap<>();
		java.util.PriorityQueue<Step> queue = new java.util.PriorityQueue<>((a, b) -> Integer.compare(a.cost(), b.cost()));
		List<Core> first = cores(level, pos);
		for (int i = 0; i < first.size(); i++) {
			if (first.get(i).pins(in)) queue.add(new Step(pos.immutable(), i, in, 0));
		}
		Map<BlockPos, Integer> out = new HashMap<>();
		while (!queue.isEmpty() && best.size() < MAX_CORES) {
			Step step = queue.poll();
			Visit key = new Visit(step.pos(), step.core());
			if (best.containsKey(key)) continue;
			best.put(key, step.cost());
			Core core = cores(level, step.pos()).get(step.core());
			for (Direction face : Direction.values()) {
				int c = core.crossing(step.in(), face, mode);
				if (face == step.in() || c < 0) continue;
				BlockPos beyond = step.pos().relative(face);
				int total = step.cost() + c;
				if (ConductiveCopper.loaded(level, beyond) && is(level.getBlockState(beyond))) {
					List<Core> next = cores(level, beyond);
					for (int i = 0; i < next.size(); i++) {
						Core other = next.get(i);
						if (other.pins(face.getOpposite()) && java.util.Objects.equals(other.colour(), core.colour())) {
							queue.add(new Step(beyond, i, face.getOpposite(), total));
						}
					}
				} else if (total < out.getOrDefault(beyond, Integer.MAX_VALUE)) {
					out.put(beyond, total);
					exits.removeIf(exit -> exit.beyond().equals(beyond));
					exits.add(new Exit(beyond, face, total));
				}
			}
		}
		return exits;
	}

	/**
	 * What the part is, for Block Tip: a single core's "One way, west to east" where a rod lets it
	 * one way, else its "Resistance" across, or "Lossless"; several cores, how many lines. Null
	 * for a miniature that carries nothing.
	 */
	public static String describe(Level level, BlockPos pos, BlockState state) {
		if (!is(state)) return null;
		List<Core> cores = cores(level, pos);
		if (cores.isEmpty()) return null;
		if (cores.size() > 1) return cores.size() + " separate lines";
		Core core = cores.get(0);
		int most = 0;
		for (Direction from : Direction.values()) for (Direction to : Direction.values()) {
			if (from == to || !core.pins(from) || !core.pins(to)) continue;
			int forward = core.cost()[to.ordinal()][from.ordinal()], backward = core.cost()[from.ordinal()][to.ordinal()];
			// The walk runs reader to source, so a signal from "from" to "to" is priced from "to".
			if (forward >= 0 && backward < 0) return "One way, " + from.getName() + " to " + to.getName();
			most = Math.max(most, forward);
		}
		return most == 0 ? "Lossless" : "Resistance " + most;
	}

	private static List<Core> cores(Level level, BlockPos pos) {
		if (level.isClientSide()) return List.of();
		long version = MinicraftCells.version(level, pos);
		if (version == Long.MIN_VALUE) return List.of();
		Map<BlockPos, Table> tables;
		synchronized (TABLES) {
			tables = TABLES.computeIfAbsent(level, l -> new HashMap<>());
			Table known = tables.get(pos);
			if (known != null && known.version() == version) return known.cores();
		}
		List<Core> cores = MinicraftCells.cores(level, pos);
		synchronized (TABLES) {
			tables.put(pos.immutable(), new Table(version, cores));
		}
		synchronized (KNOWN) {
			KNOWN.computeIfAbsent(level, l -> new HashMap<>()).put(pos.immutable(), version);
		}
		return cores;
	}

	/** Miniatures beside this line whose core facing it holds an iron chain cell: fuses a surge blows. */
	public static List<BlockPos> fusesBeside(Level level, Set<BlockPos> line) {
		if (!AVAILABLE) return List.of();
		List<BlockPos> fuses = new ArrayList<>();
		for (BlockPos pos : line) {
			for (Direction dir : Direction.values()) {
				BlockPos next = pos.relative(dir);
				if (fuses.contains(next) || !ConductiveCopper.loaded(level, next) || !is(level.getBlockState(next))) continue;
				for (Core core : cores(level, next)) {
					if (core.fuse() && core.pins(dir.getOpposite())) {
						fuses.add(next);
						break;
					}
				}
			}
		}
		return fuses;
	}

	/** Blows a miniature's fuse: its chain cells cleared, and the lines beside it woken next tick. */
	public static void blow(ServerLevel level, BlockPos pos) {
		if (MinicraftCells.blow(level, pos) == 0) return;
		synchronized (PENDING) {
			PENDING.computeIfAbsent(level, l -> new HashSet<>()).add(pos.immutable());
		}
	}

	/** A block changed: a miniature come or gone wakes the lines beside it once its cells can be read. */
	public static void placed(Level level, BlockPos pos, BlockState state, BlockState old) {
		if (!AVAILABLE || level.isClientSide() || (!is(state) && !is(old))) return;
		QuietNetworks.forget(level);
		synchronized (PENDING) {
			PENDING.computeIfAbsent(level, l -> new HashSet<>()).add(pos.immutable());
		}
	}

	public static void tick(ServerLevel level) {
		if (!AVAILABLE) return;
		Set<BlockPos> waking;
		synchronized (PENDING) {
			waking = PENDING.remove(level);
		}
		if (waking == null) waking = new HashSet<>();
		if (level.getGameTime() % WATCH == 0) {
			// A miniature worked or rebuilt in place changes its cells with no block changing.
			synchronized (KNOWN) {
				Map<BlockPos, Long> known = KNOWN.get(level);
				if (known != null) {
					Set<BlockPos> watched = waking;
					known.entrySet().removeIf(entry -> {
						if (!ConductiveCopper.loaded(level, entry.getKey())) return true;
						long now = MinicraftCells.version(level, entry.getKey());
						if (now == entry.getValue()) return false;
						watched.add(entry.getKey());
						return true;
					});
				}
			}
		}
		if (waking.isEmpty()) return;
		QuietNetworks.forget(level);
		ConductiveCopper.clearSignalCache();
		for (BlockPos pos : waking) {
			synchronized (TABLES) {
				Map<BlockPos, Table> tables = TABLES.get(level);
				if (tables != null) tables.remove(pos);
			}
			Set<BlockPos> lines = new HashSet<>();
			for (Direction dir : Direction.values()) {
				BlockPos next = pos.relative(dir);
				if (!ConductiveCopper.loaded(level, next)) continue;
				BlockState state = level.getBlockState(next);
				if (ConductiveCopper.isConductor(state)) lines.add(next);
				// A neighbour that is itself a miniature: the lines past the run it starts.
				if (is(state)) for (Direction in : Direction.values()) {
					for (Exit exit : joined(level, next, in)) lines.add(exit.beyond());
				}
			}
			for (BlockPos line : lines) {
				if (ConductiveCopper.loaded(level, line) && ConductiveCopper.isConductor(level.getBlockState(line))) NetworkWake.wake(level, line);
			}
		}
	}
}
