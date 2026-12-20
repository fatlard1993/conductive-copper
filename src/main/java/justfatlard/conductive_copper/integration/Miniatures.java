package justfatlard.conductive_copper.integration;

import justfatlard.conductive_copper.Cells;
import justfatlard.conductive_copper.ConductiveCopper;
import justfatlard.conductive_copper.NetworkWake;
import justfatlard.conductive_copper.Overdrive;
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

	static {
		if (AVAILABLE) MinicraftCells.readComparator();
	}

	/** What a comparator reads from a capacitor part: its charge, as a full-size plate gives; -1 for any other. */
	static int comparator(Level level, BlockPos pos) {
		if (level.isClientSide() || !is(level.getBlockState(pos))) return -1;
		Parts parts = parts(level, pos);
		for (int d = 0; d < parts.devices().size(); d++) {
			if (parts.devices().get(d).capacitor()) return live(level, pos, parts)[d].shown();
		}
		return -1;
	}
	private static final Identifier ID = Identifier.fromNamespaceAndPath("minicraft-justfatlard", "miniature");
	private static Block block;

	/** A way out of a miniature: the block past the face it leaves by, and what the crossing costs. */
	public record Exit(BlockPos beyond, Direction face, int cost) {}

	/**
	 * One core: the wool colour it is wrapped in, or null, the faces it has pins on, and its
	 * crossing costs, face to face, from the reader's side to the source's: one way through a rod;
	 * whether an iron chain cell in it makes it a fuse; what heat loses crossing it, -1 for none;
	 * the device it is part of, -1 for none; and whether it is a coil's ring, a wall.
	 */
	public record Core(Block colour, boolean[] pinFaces, boolean fuse, int heat, int[][] cost, int device, boolean wall) {
		boolean pins(Direction face) {
			return pinFaces[face.ordinal()];
		}

		/** What crossing costs, -1 for no way across; joined, any two pinned faces are, for nothing. */
		int crossing(Direction in, Direction out, Mode mode) {
			return switch (mode) {
				case SIGNAL -> cost[in.ordinal()][out.ordinal()];
				case JOINED -> !wall && pins(in) && pins(out) ? 0 : -1;
				case HEAT -> pins(in) && pins(out) ? heat : -1;
			};
		}
	}

	private enum Mode { SIGNAL, JOINED, HEAT }

	/**
	 * A capacitor, a coil, a galvanic cell or a gate built of a miniature's cells: a capacitor's two
	 * plate cores and what it holds; a coil's ring core, its turns, and the column of iron cells it rings,
	 * which coils it shares with are coupled to; a cell's copper core and the iron chain cells
	 * dipped in its water, each packed x | y << 8 | z << 16 in the world's frame; a gate's two end
	 * cores and its control core, in that order.
	 */
	public record Device(Kind kind, int[] cores, int capacity, int turns, int column, int[] iron) {
		public boolean coil() {
			return kind == Kind.COIL;
		}

		public boolean capacitor() {
			return kind == Kind.CAPACITOR;
		}
	}

	public enum Kind { CAPACITOR, COIL, CELL, GATE }

	/** What a miniature's cells make: its cores and the devices among them. */
	public record Parts(List<Core> cores, List<Device> devices) {
		static final Parts NONE = new Parts(List.of(), List.of());
	}

	/** A device's state: a capacitor's charge, a coil's current, last feed and pulse, a cell's output, or a gate's control. */
	private static final class Live {
		float level;
		int lastFeed, induced, inducedTicks, shown;
		/** A gate's output at each of its cores, in the device's order. */
		final int[] out = new int[3];
		int shownOut = -1;

		int shown() {
			return Math.max(Math.min(15, (int) level), inducedTicks > 0 ? induced : 0);
		}

		void induce(int strength, int ticks) {
			if (strength <= 0) return;
			if (inducedTicks <= 0 || strength >= induced) induced = strength;
			inducedTicks = Math.max(inducedTicks, ticks);
		}
	}

	private record States(long version, Live[] live) {}

	private static final Map<Level, Map<BlockPos, States>> LIVE = new WeakHashMap<>();
	/** The device reading its own feed, as a miniature and an index, so it is not read as its own source. */
	private static final ThreadLocal<Object> READING = new ThreadLocal<>();
	private static final int STEP = 2, KICK_TICKS = 4, PULSE_TICKS = 6, EAT_CHECK = 100;
	private static final int CHARGE_TIME = 10, LEAK_TIME = 600, RISE_TIME = 20, FALL_TIME = 10;

	private static Live[] live(Level level, BlockPos pos, Parts parts) {
		long version = MinicraftCells.version(level, pos);
		synchronized (LIVE) {
			Map<BlockPos, States> here = LIVE.computeIfAbsent(level, l -> new HashMap<>());
			States known = here.get(pos);
			if (known != null && known.version() == version && known.live().length == parts.devices().size()) return known.live();
			Live[] live = new Live[parts.devices().size()];
			Map<String, Float> saved = level instanceof ServerLevel server ? unplaced(server) : Map.of();
			for (int i = 0; i < live.length; i++) {
				live[i] = new Live();
				// A capacitor's charge saved with the world, given back the first time the part is read.
				Device device = parts.devices().get(i);
				Float charge = device.capacitor() ? saved.remove(chargeKey(pos, i, device)) : null;
				if (charge != null) live[i].level = charge;
			}
			here.put(pos.immutable(), new States(version, live));
			return live;
		}
	}

	/**
	 * Capacitor charges are saved with the world, as a full-size capacitor's are, under the part's
	 * position, which device it is and what it holds. The version is drawn again on every load, so
	 * it cannot be part of the key; the capacity stands in for it, so a part rebuilt into something
	 * else does not take the old charge.
	 */
	private static String chargeKey(BlockPos pos, int index, Device device) {
		return pos.asLong() + ":" + index + ":" + device.capacity();
	}

	private static final Map<Level, Map<String, Float>> UNPLACED = new WeakHashMap<>();
	private static final int CHECK = 20;

	private static Map<String, Float> unplaced(ServerLevel level) {
		synchronized (UNPLACED) {
			return UNPLACED.computeIfAbsent(level, l -> new HashMap<>(Saved.of(level).charges));
		}
	}

	/** Every second: saved charges given back to parts now loaded, and the charges held saved. */
	private static void keepCharges(ServerLevel level) {
		if (level.getGameTime() % CHECK != 0) return;
		Map<String, Float> unplaced = unplaced(level);
		for (String key : new ArrayList<>(unplaced.keySet())) {
			BlockPos pos;
			try {
				pos = BlockPos.of(Long.parseLong(key.split(":")[0]));
			} catch (NumberFormatException e) {
				// A key this did not write is dropped, not trusted: saved data can be edited or damaged.
				unplaced.remove(key);
				continue;
			}
			if (!ConductiveCopper.loaded(level, pos)) continue;
			if (is(level.getBlockState(pos))) parts(level, pos);
			// Read or not, a loaded part has had its chance: what it did not take was not its.
			unplaced.remove(key);
		}
		Map<String, Float> charges = new HashMap<>(unplaced);
		Map<BlockPos, States> here;
		synchronized (LIVE) {
			here = LIVE.containsKey(level) ? new HashMap<>(LIVE.get(level)) : Map.of();
		}
		for (Map.Entry<BlockPos, States> entry : here.entrySet()) {
			Parts parts = parts(level, entry.getKey());
			Live[] live = entry.getValue().live();
			for (int d = 0; d < live.length && d < parts.devices().size(); d++) {
				Device device = parts.devices().get(d);
				if (device.capacitor() && live[d].level > 0) charges.put(chargeKey(entry.getKey(), d, device), live[d].level);
			}
		}
		Saved saved = Saved.of(level);
		if (!saved.charges.equals(charges)) {
			saved.charges.clear();
			saved.charges.putAll(charges);
			saved.setDirty();
		}
	}

	private static final class Saved extends net.minecraft.world.level.saveddata.SavedData {
		private static final com.mojang.serialization.Codec<Saved> CODEC = com.mojang.serialization.Codec
			.unboundedMap(com.mojang.serialization.Codec.STRING, com.mojang.serialization.Codec.FLOAT).xmap(Saved::new, s -> s.charges);
		private static final net.minecraft.world.level.saveddata.SavedDataType<Saved> TYPE = new net.minecraft.world.level.saveddata.SavedDataType<>(
			Identifier.fromNamespaceAndPath("conductive_copper", "miniature_capacitors"), Saved::new, CODEC, net.minecraft.util.datafix.DataFixTypes.LEVEL);

		final Map<String, Float> charges;

		Saved() {
			this(Map.of());
		}

		Saved(Map<String, Float> saved) {
			charges = new HashMap<>(saved);
		}

		static Saved of(ServerLevel level) {
			return level.getDataStorage().computeIfAbsent(TYPE);
		}
	}

	/**
	 * What a device inside this miniature gives the conductor touching this face: the charge,
	 * current, steady output or passed signal of a device whose core has pins there, but never to
	 * the device reading its own feed.
	 */
	public static int sourceAt(Level level, BlockPos pos, Direction face) {
		if (!AVAILABLE || level.isClientSide()) return 0;
		Parts parts = parts(level, pos);
		if (parts.devices().isEmpty()) return 0;
		Live[] live = live(level, pos, parts);
		int best = 0;
		for (int c = 0; c < parts.cores().size(); c++) {
			Core core = parts.cores().get(c);
			if (core.device() < 0 || !core.pins(face) || reading(pos, core.device())) continue;
			Device device = parts.devices().get(core.device());
			if (device.kind() == Kind.GATE) {
				for (int i = 0; i < device.cores().length; i++) if (device.cores()[i] == c) best = Math.max(best, live[core.device()].out[i]);
			} else {
				best = Math.max(best, live[core.device()].shown());
			}
		}
		return best;
	}

	private static boolean reading(BlockPos pos, int device) {
		return READING.get() instanceof Reading r && r.pos().equals(pos) && r.device() == device;
	}

	private record Reading(BlockPos pos, int device) {}

	/** Steps every miniature with a device in it, as full-size ones step. */
	private static void stepDevices(ServerLevel level) {
		if (level.getGameTime() % STEP != 0) return;
		Map<BlockPos, States> here;
		synchronized (LIVE) {
			here = LIVE.get(level);
			if (here == null || here.isEmpty()) return;
			here = new HashMap<>(here);
		}
		for (BlockPos pos : here.keySet()) {
			if (!ConductiveCopper.loaded(level, pos) || !is(level.getBlockState(pos))) {
				synchronized (LIVE) {
					LIVE.get(level).remove(pos);
				}
				continue;
			}
			Parts parts = parts(level, pos);
			Live[] live = live(level, pos, parts);
			for (int d = 0; d < live.length; d++) {
				Device device = parts.devices().get(d);
				Live state = live[d];
				if (device.kind() == Kind.CELL) {
					// Steady while there is iron to eat; eating it the way a full-size cell does, about a chain a day.
					state.level = Cells.STRENGTH;
					if (level.getGameTime() % EAT_CHECK == 0 && level.getRandom().nextInt(Cells.DAY / EAT_CHECK) == 0) eat(level, pos, device);
					continue;
				}
				if (device.kind() == Kind.GATE) {
					// Each end passes what reaches the other, times the control over fifteen, as a quartz pillar gate does.
					int a = feed(level, pos, parts, d, device.cores()[0]), b = feed(level, pos, parts, d, device.cores()[1]);
					int control = Math.min(ConductiveCopper.REDSTONE_MAX, feed(level, pos, parts, d, device.cores()[2]));
					state.level = control;
					state.out[0] = b * control / 15;
					state.out[1] = a * control / 15;
					continue;
				}
				int feed = feed(level, pos, parts, d, -1);
				if (state.inducedTicks > 0) state.inducedTicks -= STEP;
				if (device.coil()) {
					if (feed != state.lastFeed) {
						int change = Math.abs(feed - state.lastFeed);
						for (int o = 0; o < live.length; o++) {
							Device other = parts.devices().get(o);
							if (o == d || !other.coil() || other.column() != device.column()) continue;
							int stepped = Math.min(justfatlard.conductive_copper.Coils.ceiling(other.turns()), Math.round((float) change * other.turns() / device.turns()));
							live[o].induce(stepped, PULSE_TICKS);
							Overdrive.spiked(level, stepped, PULSE_TICKS);
							justfatlard.conductive_copper.Dissipation.fromExits(level, reach(level, pos, parts, other), stepped);
						}
						if (feed == 0 && state.level >= 1) {
							int kick = justfatlard.conductive_copper.Coils.ceiling(device.turns());
							state.induce(kick, KICK_TICKS);
							Overdrive.spiked(level, kick, KICK_TICKS);
							justfatlard.conductive_copper.Dissipation.fromExits(level, reach(level, pos, parts, device), kick);
							level.sendParticles(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 8, 0.4, 0.4, 0.4, 0.05);
							level.playSound(null, pos, net.minecraft.sounds.SoundEvents.FIREWORK_ROCKET_TWINKLE, net.minecraft.sounds.SoundSource.BLOCKS, 1.0f, 1.2f);
						}
						state.lastFeed = feed;
					}
					int steady = Math.min(ConductiveCopper.REDSTONE_MAX, feed);
					if (steady > state.level) state.level = Math.min(steady, state.level + (steady - state.level) * STEP / (RISE_TIME * device.turns()) + 0.01f);
					else if (state.level > 0) state.level = Math.max(steady, state.level - state.level * STEP / (FALL_TIME * device.turns()) - 0.01f);
				} else {
					// A capacitor holds redstone's 15 at most, so high voltage stays a spike.
					int steady = Math.min(ConductiveCopper.REDSTONE_MAX, feed);
					if (steady > state.level) state.level = Math.min(steady, state.level + (steady - state.level) * STEP / ((float) CHARGE_TIME * device.capacity()) + 0.01f);
					else if (state.level > 0) state.level = Math.max(0, state.level - state.level * STEP / ((float) LEAK_TIME * device.capacity()) - 0.0005f);
				}
			}
			// Apart, since a coil can be pulsed by one stepped after it.
			for (int d = 0; d < live.length; d++) {
				int outs = live[d].out[0] | live[d].out[1] << 4;
				if (live[d].shown() == live[d].shown && outs == live[d].shownOut) continue;
				if (live[d].shown() != live[d].shown && parts.devices().get(d).capacitor()) MinicraftCells.comparatorChanged(level, pos);
				live[d].shown = live[d].shown();
				live[d].shownOut = outs;
				wakeFaces(level, pos, parts, d);
			}
		}
	}

	/**
	 * The strongest signal reaching a device's pins from outside, read without its own: at every
	 * core of the device, or at only the one given.
	 */
	private static int feed(ServerLevel level, BlockPos pos, Parts parts, int device, int only) {
		int feed = 0;
		READING.set(new Reading(pos.immutable(), device));
		try {
			for (int c = 0; c < parts.cores().size(); c++) {
				Core core = parts.cores().get(c);
				if (core.device() != device || (only >= 0 && c != only)) continue;
				for (Direction face : Direction.values()) {
					if (!core.pins(face)) continue;
					BlockPos beyond = pos.relative(face);
					if (!ConductiveCopper.loaded(level, beyond)) continue;
					BlockState state = level.getBlockState(beyond);
					if (!ConductiveCopper.isConductor(state, face.getOpposite())) continue;
					feed = Math.max(feed, ConductiveCopper.signalAt(level, beyond));
				}
			}
		} finally {
			READING.remove();
		}
		return feed;
	}

	private static void wakeFaces(ServerLevel level, BlockPos pos, Parts parts, int device) {
		QuietNetworks.forget(level);
		ConductiveCopper.clearSignalCache();
		for (Core core : parts.cores()) {
			if (core.device() != device) continue;
			for (Direction face : Direction.values()) {
				BlockPos beyond = pos.relative(face);
				if (core.pins(face) && ConductiveCopper.loaded(level, beyond) && ConductiveCopper.isConductor(level.getBlockState(beyond))) {
					NetworkWake.wake(level, beyond);
				}
			}
		}
	}

	private record Table(long version, Parts parts) {}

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

	/** The full blocks a device's cores hand its signal to, by what reaching each costs inside the miniatures. */
	private static Map<BlockPos, Integer> reach(Level level, BlockPos pos, Parts parts, Device device) {
		Map<BlockPos, Integer> out = new HashMap<>();
		for (int c : device.cores()) {
			Core core = parts.cores().get(c);
			for (Direction face : Direction.values()) {
				if (!core.pins(face)) continue;
				BlockPos beyond = pos.relative(face);
				if (ConductiveCopper.loaded(level, beyond) && !is(level.getBlockState(beyond))) out.merge(beyond.immutable(), 0, Math::min);
				for (Exit exit : exits(level, pos, face)) out.merge(exit.beyond(), exit.cost(), Math::min);
			}
		}
		return out;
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
	 * What the part is, for Block Tip: its first device, a capacitor's charge, a gate's control, a
	 * cell's chains left, or "Coil" or "Coupled"; else a single core's "One way, west to east" where
	 * a rod lets it one way, else its "Resistance" across, or "Lossless"; several cores, how many
	 * lines. Null for a miniature that carries nothing.
	 */
	public static String describe(Level level, BlockPos pos, BlockState state) {
		if (!is(state)) return null;
		Parts parts = parts(level, pos);
		if (!parts.devices().isEmpty()) {
			Live[] live = live(level, pos, parts);
			for (int d = 0; d < live.length; d++) {
				Device device = parts.devices().get(d);
				if (device.capacitor()) return "Capacitor " + live[d].shown() + "/15, holds " + device.capacity();
				if (device.kind() == Kind.GATE) return "Gate, control " + (int) live[d].level + "/15";
				if (device.kind() == Kind.CELL) return "Cell, " + device.iron().length + (device.iron().length == 1 ? " chain" : " chains") + " left";
			}
			long coils = parts.devices().stream().filter(Device::coil).count();
			boolean coupled = parts.devices().stream().filter(Device::coil).map(Device::column).distinct().count() < coils;
			return coupled ? "Coupled" : "Coil";
		}
		List<Core> cores = parts.cores();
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
		return parts(level, pos).cores();
	}

	private static Parts parts(Level level, BlockPos pos) {
		if (level.isClientSide()) return Parts.NONE;
		long version = MinicraftCells.version(level, pos);
		if (version == Long.MIN_VALUE) return Parts.NONE;
		Map<BlockPos, Table> tables;
		synchronized (TABLES) {
			tables = TABLES.computeIfAbsent(level, l -> new HashMap<>());
			Table known = tables.get(pos);
			if (known != null && known.version() == version) return known.parts();
		}
		Parts parts = MinicraftCells.cores(level, pos);
		synchronized (TABLES) {
			tables.put(pos.immutable(), new Table(version, parts));
		}
		synchronized (KNOWN) {
			KNOWN.computeIfAbsent(level, l -> new HashMap<>()).put(pos.immutable(), version);
		}
		// A part with a device in it steps from now on.
		if (!parts.devices().isEmpty()) live(level, pos, parts);
		return parts;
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

	/**
	 * A cell inside this miniature eats one of the iron chain cells dipped in its water, as a
	 * full-size cell eats a chain. Whether one went: false with no cell here.
	 */
	public static boolean eat(ServerLevel level, BlockPos pos) {
		if (!AVAILABLE) return false;
		for (Device device : parts(level, pos).devices()) {
			if (device.kind() == Kind.CELL) return eat(level, pos, device);
		}
		return false;
	}

	private static boolean eat(ServerLevel level, BlockPos pos, Device device) {
		for (int packed : device.iron()) {
			if (!MinicraftCells.eat(level, pos, packed & 0xFF, packed >> 8 & 0xFF, packed >> 16 & 0xFF)) continue;
			level.sendParticles(net.minecraft.core.particles.ParticleTypes.BUBBLE_POP, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 10, 0.3, 0.3, 0.3, 0.02);
			level.playSound(null, pos, net.minecraft.sounds.SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, net.minecraft.sounds.SoundSource.BLOCKS, 1.0f, 0.8f);
			// The cell reads again with less iron, or none and no output: its lines wake once it can be read.
			synchronized (PENDING) {
				PENDING.computeIfAbsent(level, l -> new HashSet<>()).add(pos.immutable());
			}
			return true;
		}
		return false;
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
		stepDevices(level);
		keepCharges(level);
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
