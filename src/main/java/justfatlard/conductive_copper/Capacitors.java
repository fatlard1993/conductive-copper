package justfatlard.conductive_copper;

import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.GlazedTerracottaBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * A capacitor, built rather than crafted: two parallel plates of full copper blocks with one layer
 * between them of something that does not conduct. Wool holds least, then glass, terracotta, and
 * glazed terracotta most; each block of filling between a pair of plate blocks adds what it holds,
 * so bigger plates hold more. Air holds nothing: two copper lines a block apart are a common
 * compact layout, and they must not start remembering their signal.
 *
 * <p>The charge, 0 to 15 and never past it, so high voltage stays a spike and no capacitor holds
 * a line where it shocks, climbs toward the signal feeding either plate, fast at first and then
 * slower, the more slowly the more the capacitor holds and the more its plates have weathered.
 * Both plates give the charge to their lines as a source, so when the feed goes the lines stay
 * live while it lasts. It leaks slowly, four times as fast in rain or with water touching it, and
 * empties at once if either line is grounded. Join its plates while it is charged and it empties at
 * once as a surge through whatever joins them, strong enough from half charge to blow a fuse. With a
 * block of coal on each line facing across one block of air, it arcs over from half charge in a
 * flash ({@link ArcLamps}).
 *
 * <p>The structure is found again whenever a block in or beside one changes. Each capacitor's
 * charge is saved, an empty one's too, under the plate's lowest corner and the axis across the gap,
 * and that is how one is found again after a load or when its chunk comes back.
 */
public final class Capacitors {
	private Capacitors() {}

	public static final int MAX_AREA = 64;
	/** Ticks per unit held to charge most of the way, through fresh copper. */
	private static final int CHARGE_TIME = 10;
	/** Ticks per unit held to leak most of the way, dry. */
	private static final int LEAK_TIME = 600;
	private static final int WET_LEAK = 4;
	private static final int STEP = 2;
	private static final int CHECK = 20;

	/** What one block of filling holds, or 0 if it is no capacitor's filling. */
	public static int holds(BlockState state) {
		if (state.getBlock() instanceof GlazedTerracottaBlock) return 8;
		if (state.is(BlockTags.TERRACOTTA)) return 4;
		if (state.is(BlockTags.IMPERMEABLE)) return 2;
		if (state.is(BlockTags.WOOL)) return 1;
		return 0;
	}

	static boolean isPlate(BlockState state) {
		return ConductiveCopper.isConductor(state) && !ConductiveCopper.isWater(state) && !ConductiveCopper.isRod(state)
			&& ConductiveCopper.copperEighths(state) == 0xFF;
	}

	public static final class Capacitor {
		final BlockPos anchor;
		final Direction across;
		final List<BlockPos> plateA = new ArrayList<>(), plateB = new ArrayList<>(), filling = new ArrayList<>();
		int capacity;
		float charge;
		int shown;
		/** Its plates are joined, so it holds nothing: one line feeding both plates gives no difference across it. */
		boolean shorted;

		Capacitor(BlockPos anchor, Direction across) {
			this.anchor = anchor;
			this.across = across;
		}

		String key() {
			return anchor.asLong() + ":" + across.getAxis().getSerializedName();
		}

		public int level() {
			return Math.min(ConductiveCopper.REDSTONE_MAX, (int) charge);
		}

		public int capacity() {
			return capacity;
		}
	}

	private static final class World {
		final List<Capacitor> all = new ArrayList<>();
		final Map<BlockPos, Capacitor> byCell = new HashMap<>();
		final Set<BlockPos> dirty = new HashSet<>();
		Map<String, Float> unplaced;

		void add(Capacitor cap) {
			all.add(cap);
			for (BlockPos pos : cap.plateA) byCell.put(pos, cap);
			for (BlockPos pos : cap.plateB) byCell.put(pos, cap);
			for (BlockPos pos : cap.filling) byCell.put(pos, cap);
		}

		void remove(Capacitor cap) {
			all.remove(cap);
			byCell.values().removeIf(c -> c == cap);
		}
	}

	private static final Map<Level, World> WORLDS = new WeakHashMap<>();
	private static final ThreadLocal<Capacitor> READING_FEED = new ThreadLocal<>();

	private static World world(ServerLevel level) {
		return WORLDS.computeIfAbsent(level, l -> {
			World w = new World();
			w.unplaced = new HashMap<>(Saved.of(level).charges);
			return w;
		});
	}

	/** The charge this block gives its line as a plate, or 0. Server only, and cheap: one lookup. */
	public static int at(Level level, BlockPos pos) {
		if (level.isClientSide() || !(level instanceof ServerLevel server)) return 0;
		World w = WORLDS.get(server);
		if (w == null || w.all.isEmpty()) return 0;
		Capacitor cap = w.byCell.get(pos);
		if (cap == null || cap == READING_FEED.get() || cap.filling.contains(pos)) return 0;
		return cap.level();
	}

	public static Capacitor of(Level level, BlockPos pos) {
		if (!(level instanceof ServerLevel server)) return null;
		World w = WORLDS.get(server);
		return w == null ? null : w.byCell.get(pos);
	}

	public static void placed(Level level, BlockPos pos, BlockState state, BlockState old) {
		if (!(level instanceof ServerLevel server)) return;
		boolean matters = isPlate(state) || isPlate(old) || holds(state) > 0 || holds(old) > 0;
		if (!matters) return;
		world(server).dirty.add(pos.immutable());
	}

	public static void tick(ServerLevel level) {
		World w = world(level);
		if (!w.dirty.isEmpty()) rebuild(level, w);
		if (!w.unplaced.isEmpty() && level.getGameTime() % CHECK == 0) place(level, w);
		if (w.all.isEmpty() || level.getGameTime() % STEP != 0) return;

		boolean check = level.getGameTime() % CHECK == 0;
		boolean changed = false;
		for (Capacitor cap : new ArrayList<>(w.all)) {
			// Gone with its chunk: back to a saved charge, placed again when the chunk loads.
			if (!ConductiveCopper.loaded(level, cap.anchor) || !ConductiveCopper.loaded(level, cap.plateB.get(0))) {
				w.unplaced.put(cap.key(), cap.charge);
				w.remove(cap);
				changed = true;
				continue;
			}
			changed |= step(level, cap, check);
		}
		if (changed || check) save(level, w);
	}

	private static boolean step(ServerLevel level, Capacitor cap, boolean check) {
		float before = cap.charge;
		if (check) {
			Set<BlockPos> line = Surges.line(level, cap.plateA.get(0));
			cap.shorted = line.contains(cap.plateB.get(0));
			// Joined while charged: it empties at once, through whatever joins it.
			if (cap.shorted && cap.level() >= 1) Surges.surge(level, cap.plateA.get(0), line, cap.level());
			// Coal on each line across a block of air: from half charge it arcs over, and empties.
			if (!cap.shorted && cap.level() >= ArcLamps.STRIKES) {
				BlockPos arc = ArcLamps.gapBetween(level, line, Surges.line(level, cap.plateB.get(0)));
				if (arc != null) {
					cap.charge = 0;
					ArcLamps.strike(level, arc);
				}
			}
		}
		if (cap.shorted || (check && grounded(level, cap))) {
			cap.charge = 0;
		} else {
			int feed;
			READING_FEED.set(cap);
			try {
				feed = Math.min(ConductiveCopper.REDSTONE_MAX, Math.max(ConductiveCopper.signalAt(level, cap.plateA.get(0)), ConductiveCopper.signalAt(level, cap.plateB.get(0))));
			} finally {
				READING_FEED.remove();
			}
			if (feed > cap.charge) {
				float time = CHARGE_TIME * cap.capacity * (1 + weathering(level, cap));
				cap.charge = Math.min(feed, cap.charge + (feed - cap.charge) * STEP / time + 0.01f);
			} else if (cap.charge > 0) {
				float time = (float) LEAK_TIME * cap.capacity / (wet(level, cap) ? WET_LEAK : 1);
				cap.charge = Math.max(0, cap.charge - cap.charge * STEP / time - 0.0005f);
			}
		}

		if (cap.level() != cap.shown) {
			cap.shown = cap.level();
			QuietNetworks.forget(level);
			NetworkWake.wake(level, cap.plateA.get(0));
			NetworkWake.wake(level, cap.plateB.get(0));
		}
		return cap.charge != before;
	}

	/** How much the plates have weathered, on average: what a block of them costs a signal. */
	private static float weathering(ServerLevel level, Capacitor cap) {
		int total = 0;
		for (BlockPos pos : cap.plateA) total += ConductiveCopper.getResistance(level.getBlockState(pos).getBlock());
		return (float) total / cap.plateA.size();
	}

	private static boolean wet(ServerLevel level, Capacitor cap) {
		for (List<BlockPos> part : List.of(cap.plateA, cap.plateB, cap.filling)) {
			for (BlockPos pos : part) {
				if (level.isRainingAt(pos.above())) return true;
				for (Direction dir : Direction.values()) {
					BlockPos next = pos.relative(dir);
					if (ConductiveCopper.loaded(level, next) && ConductiveCopper.isWater(level.getBlockState(next))) return true;
				}
			}
		}
		return false;
	}

	private static boolean grounded(ServerLevel level, Capacitor cap) {
		for (BlockPos plate : List.of(cap.plateA.get(0), cap.plateB.get(0))) {
			BlockPos ground = Surges.groundOf(level, Surges.line(level, plate));
			if (ground != null) {
				if (cap.charge >= 1) {
					level.sendParticles(ParticleTypes.ELECTRIC_SPARK, ground.getX() + 0.5, ground.getY() + 0.5, ground.getZ() + 0.5, 12, 0.3, 0.3, 0.3, 0.1);
					level.playSound(null, ground, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 0.5f, 2.0f);
				}
				return true;
			}
		}
		return false;
	}

	private static void rebuild(ServerLevel level, World w) {
		Set<BlockPos> dirty = new HashSet<>(w.dirty);
		w.dirty.clear();
		Set<BlockPos> seeds = new HashSet<>();
		Map<String, Float> kept = new HashMap<>();
		float carried = 0;

		for (BlockPos pos : dirty) {
			for (Direction dir : Direction.values()) {
				Capacitor near = w.byCell.get(pos.relative(dir));
				if (near != null) {
					kept.put(near.key(), near.charge);
					carried = Math.max(carried, near.charge);
					seeds.addAll(near.plateA);
					w.remove(near);
				}
			}
			Capacitor here = w.byCell.get(pos);
			if (here != null) {
				kept.put(here.key(), here.charge);
				carried = Math.max(carried, here.charge);
				seeds.addAll(here.plateA);
				w.remove(here);
			}
			seeds.add(pos);
			for (Direction dir : Direction.values()) {
				seeds.add(pos.relative(dir));
				seeds.add(pos.relative(dir, 2));
			}
		}

		for (BlockPos seed : seeds) {
			if (w.byCell.containsKey(seed) || !ConductiveCopper.loaded(level, seed)) continue;
			Capacitor cap = find(level, seed);
			if (cap == null) continue;
			Float same = kept.get(cap.key());
			Float saved = w.unplaced.remove(cap.key());
			// Rebuilt the same: its charge is kept. Changed shape: it keeps what the old one held, at most.
			cap.charge = same != null ? same : saved != null ? saved : Math.min(carried, 15);
			cap.shown = cap.level();
			w.add(cap);
			QuietNetworks.forget(level);
			NetworkWake.wake(level, cap.plateA.get(0));
			NetworkWake.wake(level, cap.plateB.get(0));
		}
		save(level, w);
	}

	/** After a load: find the capacitors saved charges belong to, once their blocks are loaded. */
	private static void place(ServerLevel level, World w) {
		w.unplaced.entrySet().removeIf(entry -> {
			String[] parts = entry.getKey().split(":");
			// A key this did not write is dropped, not trusted: saved data can be edited or damaged.
			Direction.Axis axis = parts.length == 2 ? Direction.Axis.byName(parts[1]) : null;
			BlockPos anchor;
			try {
				anchor = BlockPos.of(Long.parseLong(parts[0]));
			} catch (NumberFormatException e) {
				return true;
			}
			if (axis == null) return true;
			Direction across = Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE);
			if (!ConductiveCopper.loaded(level, anchor) || !ConductiveCopper.loaded(level, anchor.relative(across, 2))) return false;
			Capacitor cap = findAcross(level, anchor, across);
			if (cap != null && cap.key().equals(entry.getKey()) && !w.byCell.containsKey(anchor)) {
				cap.charge = entry.getValue();
				cap.shown = cap.level();
				w.add(cap);
			}
			return true;
		});
	}

	/** A capacitor this copper block is a plate of, or null. */
	static Capacitor find(Level level, BlockPos pos) {
		if (!isPlate(level.getBlockState(pos))) return null;
		for (Direction.Axis axis : Direction.Axis.values()) {
			Direction across = Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE);
			for (BlockPos plateA : List.of(pos, pos.relative(across, -2))) {
				if (!cell(level, plateA, across)) continue;
				return findAcross(level, plateA, across);
			}
		}
		return null;
	}

	private static boolean cell(Level level, BlockPos plateA, Direction across) {
		return ConductiveCopper.loaded(level, plateA) && ConductiveCopper.loaded(level, plateA.relative(across, 2))
			&& isPlate(level.getBlockState(plateA))
			&& holds(level.getBlockState(plateA.relative(across))) > 0
			&& isPlate(level.getBlockState(plateA.relative(across, 2)));
	}

	private static Capacitor findAcross(Level level, BlockPos start, Direction across) {
		if (!cell(level, start, across)) return null;
		Set<BlockPos> plate = new HashSet<>();
		ArrayDeque<BlockPos> frontier = new ArrayDeque<>();
		plate.add(start.immutable());
		frontier.add(start.immutable());
		while (!frontier.isEmpty() && plate.size() < MAX_AREA) {
			BlockPos node = frontier.poll();
			for (Direction dir : Direction.values()) {
				if (dir.getAxis() == across.getAxis()) continue;
				BlockPos next = node.relative(dir);
				if (plate.contains(next) || !cell(level, next, across)) continue;
				plate.add(next);
				frontier.add(next);
			}
		}

		BlockPos anchor = plate.stream().min(BlockPos::compareTo).orElseThrow();
		Capacitor cap = new Capacitor(anchor, across);
		for (BlockPos pos : plate) {
			cap.plateA.add(pos);
			cap.filling.add(pos.relative(across));
			cap.plateB.add(pos.relative(across, 2));
			cap.capacity += holds(level.getBlockState(pos.relative(across)));
		}
		cap.plateA.sort(BlockPos::compareTo);
		cap.plateB.sort(BlockPos::compareTo);
		return cap;
	}

	private static void save(ServerLevel level, World w) {
		Saved saved = Saved.of(level);
		saved.charges.clear();
		saved.charges.putAll(w.unplaced);
		for (Capacitor cap : w.all) {
			saved.charges.put(cap.key(), cap.charge);
		}
		saved.setDirty();
	}

	private static final class Saved extends SavedData {
		private static final Codec<Saved> CODEC = Codec.unboundedMap(Codec.STRING, Codec.FLOAT).xmap(Saved::new, s -> s.charges);
		private static final SavedDataType<Saved> TYPE = new SavedDataType<>(
			Identifier.fromNamespaceAndPath("conductive_copper", "capacitors"), Saved::new, CODEC, DataFixTypes.LEVEL);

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
}
