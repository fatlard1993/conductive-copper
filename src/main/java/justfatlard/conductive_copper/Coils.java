package justfatlard.conductive_copper;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.server.level.ServerLevel;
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
 * A coil, built rather than crafted: copper on all four sides of an iron block, a ring around it,
 * and more rings around a taller column of iron for more turns. It resists change. A signal reaching
 * the ring from outside builds up in it over a second or two, rather than at once, and when the
 * signal is cut the coil keeps the line live a moment longer while its current dies away; each turn
 * makes both slower.
 *
 * <p>The ring is a wall to the walk: nothing crosses it as copper. Each ring block gives what is
 * beside it the coil's current as a source, and the coil follows the strongest signal reaching any
 * ring block from outside, read without its own. Its current is momentary and is not saved: a coil
 * goes with its chunk, and is found again, empty, when the chunk loads.
 *
 * <p>Cut a live coil's feed to nothing and it kicks back: a spark, and a moment of its {@link #ceiling} on
 * its lines before its current dies away. Two coils on one column of iron blocks are a transformer:
 * a change in what feeds either one crosses to the other as a pulse, scaled by their turns, while a
 * steady signal does not cross at all. And a live coil warms its own iron, half its current at
 * most {@link #MAX_WARMTH}: enough to melt snow and warm a cellar, never hot enough to burn or
 * smelt, so a coil is never a furnace without fuel.
 */
public final class Coils {
	private Coils() {}

	public static final int MAX_TURNS = 16;

	/**
	 * The strongest spike a coil of this many turns throws, kicked or stepped up: one past redstone
	 * for each turn, so a single ring just reaches {@link ConductiveCopper#SHOCKS} and the most
	 * turns reach {@link ConductiveCopper#METAL_MAX}. More power takes more turns, whatever the ratio.
	 */
	public static int ceiling(int turns) {
		return Math.min(ConductiveCopper.METAL_MAX, ConductiveCopper.REDSTONE_MAX + turns);
	}
	/** Ticks per turn for the current to build most of the way. */
	private static final int RISE_TIME = 20;
	/** Ticks per turn for it to die most of the way. */
	private static final int FALL_TIME = 10;
	private static final int STEP = 2;
	/** How long a kick and a transformer's pulse last, in ticks. */
	private static final int KICK_TICKS = 4, PULSE_TICKS = 6;
	/** The most a coil warms its iron: one below hot. */
	public static final int MAX_WARMTH = Heat.HOT - 1;
	/** How far up and down a column of iron a transformer's coils may be from each other. */
	private static final int MAX_COLUMN = 32;

	public static final class Coil {
		final BlockPos core;
		final List<BlockPos> ring = new ArrayList<>();
		int turns;
		float current;
		int shown, warmthShown;
		int lastFeed;
		int induced, inducedTicks;
		final List<Coil> coupled = new ArrayList<>();

		Coil(BlockPos core) {
			this.core = core;
		}

		public int level() {
			return Math.max(Math.min(15, (int) current), inducedTicks > 0 ? induced : 0);
		}

		/**
		 * How warm the coil keeps its iron: from its current alone, not a kick or a pulse, and half
		 * of it rounded down, so heat turned back into a signal, by a thermocouple feeding the coil,
		 * loses at least half each time round and dies away rather than running on from nothing.
		 */
		int warmth() {
			return Math.min(MAX_WARMTH, (int) current / 2);
		}

		void induce(int strength, int ticks) {
			if (strength <= 0) return;
			if (inducedTicks <= 0 || strength >= induced) induced = strength;
			inducedTicks = Math.max(inducedTicks, ticks);
		}

		public int turns() {
			return turns;
		}
	}

	private static final class World {
		final List<Coil> all = new ArrayList<>();
		final Map<BlockPos, Coil> byRing = new HashMap<>();
		final Map<BlockPos, Coil> byIron = new HashMap<>();
		final Set<BlockPos> dirty = new HashSet<>();

		void add(Coil coil) {
			all.add(coil);
			for (BlockPos pos : coil.ring) byRing.putIfAbsent(pos, coil);
			for (int i = 0; i < coil.turns; i++) byIron.putIfAbsent(coil.core.above(i), coil);
		}

		void remove(Coil coil) {
			all.remove(coil);
			byRing.values().removeIf(c -> c == coil);
			byIron.values().removeIf(c -> c == coil);
		}
	}

	private static final Map<Level, World> WORLDS = new WeakHashMap<>();
	private static final ThreadLocal<Coil> READING_FEED = new ThreadLocal<>();

	private static World world(ServerLevel level) {
		return WORLDS.computeIfAbsent(level, l -> new World());
	}

	/** The coil this block is a ring of, or null. Server only: one lookup. */
	public static Coil of(Level level, BlockPos pos) {
		if (level.isClientSide() || !(level instanceof ServerLevel server)) return null;
		World w = WORLDS.get(server);
		if (w == null || w.all.isEmpty()) return null;
		return w.byRing.get(pos);
	}

	/** What Block Tip shows on a coil's ring: "Coil 9/15, 2 turns", its current, or null. */
	public static String describe(Level level, BlockPos pos) {
		Coil coil = of(level, pos);
		return coil == null ? null : "Coil " + ConductiveCopper.shown(coil.level()) + ", " + coil.turns() + (coil.turns() == 1 ? " turn" : " turns");
	}

	/** Whether the coil this ring block belongs to is the one reading its own feed. */
	public static boolean reading(Coil coil) {
		return coil == READING_FEED.get();
	}

	/** How warm a live coil keeps this block of its iron, or 0. Server only: one lookup. */
	public static int warmth(Level level, BlockPos pos) {
		if (level.isClientSide() || !(level instanceof ServerLevel server)) return 0;
		World w = WORLDS.get(server);
		if (w == null || w.all.isEmpty()) return 0;
		Coil coil = w.byIron.get(pos);
		return coil == null ? 0 : coil.warmth();
	}

	public static int at(Level level, BlockPos pos) {
		Coil coil = of(level, pos);
		return coil == null || reading(coil) ? 0 : coil.level();
	}

	public static void placed(Level level, BlockPos pos, BlockState state, BlockState old) {
		if (!(level instanceof ServerLevel server)) return;
		boolean matters = state.is(Blocks.IRON_BLOCK) || old.is(Blocks.IRON_BLOCK) || Cells.isCopper(state) || Cells.isCopper(old);
		if (matters) world(server).dirty.add(pos.immutable());
	}

	public static void loaded(ServerLevel level, LevelChunk chunk) {
		LevelChunkSection[] sections = chunk.getSections();
		for (int i = 0; i < sections.length; i++) {
			LevelChunkSection section = sections[i];
			if (section.hasOnlyAir() || !section.maybeHas(state -> state.is(Blocks.IRON_BLOCK))) continue;
			int baseY = chunk.getSectionYFromSectionIndex(i) << 4;
			for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) {
				if (section.getBlockState(x, y, z).is(Blocks.IRON_BLOCK)) {
					world(level).dirty.add(new BlockPos(chunk.getPos().getMinBlockX() + x, baseY + y, chunk.getPos().getMinBlockZ() + z));
				}
			}
		}
	}

	public static void tick(ServerLevel level) {
		World w = world(level);
		// Gone with its chunk: let go, and found again when the chunk loads.
		List<Coil> gone = w.all.stream().filter(coil -> !ConductiveCopper.loaded(level, coil.core)).toList();
		if (!gone.isEmpty()) {
			gone.forEach(w::remove);
			couple(level, w);
		}
		if (!w.dirty.isEmpty()) rebuild(level, w);
		if (w.all.isEmpty() || level.getGameTime() % STEP != 0) return;

		for (Coil coil : new ArrayList<>(w.all)) {
			int feed = 0;
			READING_FEED.set(coil);
			try {
				for (BlockPos pos : coil.ring) feed = Math.max(feed, ConductiveCopper.signalAt(level, pos));
			} finally {
				READING_FEED.remove();
			}
			if (coil.inducedTicks > 0) coil.inducedTicks -= STEP;
			if (feed != coil.lastFeed) {
				// Only a change crosses the shared iron, by the ratio of the turns.
				int change = Math.abs(feed - coil.lastFeed);
				for (Coil other : coil.coupled) {
					int stepped = Math.min(ceiling(other.turns), Math.round((float) change * other.turns / coil.turns));
					other.induce(stepped, PULSE_TICKS);
					Overdrive.spiked(level, stepped, PULSE_TICKS);
					Dissipation.fromWall(level, other.ring, stepped);
				}
				if (feed == 0 && coil.current >= 1) kick(level, coil);
				coil.lastFeed = feed;
			}
			// The current is redstone's: a spike on the feed crosses as a change, never builds up.
			int steady = Math.min(ConductiveCopper.REDSTONE_MAX, feed);
			if (steady > coil.current) {
				coil.current = Math.min(steady, coil.current + (steady - coil.current) * STEP / (RISE_TIME * coil.turns) + 0.01f);
			} else if (coil.current > 0) {
				coil.current = Math.max(steady, coil.current - coil.current * STEP / (FALL_TIME * coil.turns) - 0.01f);
			}
		}
		// Apart, since a coil can be pulsed by one stepped after it.
		for (Coil coil : new ArrayList<>(w.all)) {
			if (!ConductiveCopper.loaded(level, coil.core)) continue;
			if (coil.level() != coil.shown) {
				coil.shown = coil.level();
				wakeAround(level, coil);
			}
			if (coil.warmth() != coil.warmthShown) {
				coil.warmthShown = coil.warmth();
				HeatChanges.changed(level, coil.core);
			}
		}
	}

	/** The field collapsing when the feed is cut: a spark across the ring, and a moment of its {@link #ceiling}, as metal alone can carry. */
	private static void kick(ServerLevel level, Coil coil) {
		coil.induce(ceiling(coil.turns), KICK_TICKS);
		Overdrive.spiked(level, ceiling(coil.turns), KICK_TICKS);
		Dissipation.fromWall(level, coil.ring, ceiling(coil.turns));
		for (BlockPos pos : coil.ring) {
			level.sendParticles(ParticleTypes.ELECTRIC_SPARK, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 4, 0.3, 0.3, 0.3, 0.05);
		}
		level.playSound(null, coil.core, SoundEvents.FIREWORK_ROCKET_TWINKLE, SoundSource.BLOCKS, 1.0f, 1.2f);
	}

	/** Coils on the same column of iron blocks as each other share a core: a transformer. */
	private static void couple(ServerLevel level, World w) {
		Map<BlockPos, Coil> byCore = new HashMap<>();
		for (Coil coil : w.all) {
			coil.coupled.clear();
			byCore.put(coil.core, coil);
		}
		for (Coil coil : w.all) {
			for (int way : new int[] {-1, 1}) {
				BlockPos at = way < 0 ? coil.core.below() : coil.core.above(coil.turns);
				for (int i = 0; i < MAX_COLUMN && iron(level, at); i++) {
					Coil other = byCore.get(at);
					if (other != null && other != coil && !coil.coupled.contains(other)) coil.coupled.add(other);
					at = at.relative(way < 0 ? Direction.DOWN : Direction.UP);
				}
			}
		}
	}

	/** Every line touching the ring, which a wake from the ring itself would not reach past the wall. */
	private static void wakeAround(ServerLevel level, Coil coil) {
		QuietNetworks.forget(level);
		for (BlockPos pos : coil.ring) {
			NetworkWake.wake(level, pos);
			for (Direction dir : Direction.values()) {
				BlockPos next = pos.relative(dir);
				if (coil.ring.contains(next) || !ConductiveCopper.loaded(level, next)) continue;
				if (ConductiveCopper.isConductor(level.getBlockState(next))) NetworkWake.wake(level, next);
			}
		}
	}

	private static void rebuild(ServerLevel level, World w) {
		Set<BlockPos> seeds = new HashSet<>();
		for (BlockPos pos : w.dirty) {
			Coil here = w.byRing.get(pos);
			if (here != null) w.remove(here);
			for (Direction dir : Direction.values()) {
				Coil near = w.byRing.get(pos.relative(dir));
				if (near != null) w.remove(near);
			}
			seeds.add(pos);
			for (Direction dir : Direction.values()) seeds.add(pos.relative(dir));
		}
		w.dirty.clear();
		// A coil whose core was removed is found by the walk down from its old ring, not from here.
		w.all.removeIf(coil -> !iron(level, coil.core));
		w.byRing.values().removeIf(coil -> !w.all.contains(coil));

		for (BlockPos seed : seeds) {
			if (!iron(level, seed) || !ringed(level, seed)) continue;
			BlockPos core = seed;
			while (iron(level, core.below()) && ringed(level, core.below())) core = core.below();
			BlockPos bottom = core;
			if (w.all.stream().anyMatch(c -> c.core.equals(bottom))) continue;
			Coil coil = new Coil(bottom);
			BlockPos turn = bottom;
			while (coil.turns < MAX_TURNS && iron(level, turn) && ringed(level, turn)) {
				for (Direction dir : Direction.Plane.HORIZONTAL) coil.ring.add(turn.relative(dir).immutable());
				coil.turns++;
				turn = turn.above();
			}
			w.add(coil);
			wakeAround(level, coil);
		}
		couple(level, w);
	}

	private static boolean iron(Level level, BlockPos pos) {
		return ConductiveCopper.loaded(level, pos) && level.getBlockState(pos).is(Blocks.IRON_BLOCK);
	}

	private static boolean ringed(Level level, BlockPos iron) {
		for (Direction dir : Direction.Plane.HORIZONTAL) {
			BlockPos side = iron.relative(dir);
			if (!ConductiveCopper.loaded(level, side) || !Cells.isCopper(level.getBlockState(side))) return false;
		}
		return true;
	}
}
