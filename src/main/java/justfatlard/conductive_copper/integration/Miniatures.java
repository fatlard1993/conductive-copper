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
 * block's resistance shrunk to its size. Two paths that never touch inside are two lines through
 * one block, so a crossover is just copper built that way, and wool around the copper is what
 * keeps the pins to the ends of a wire. A chip's cells are only its look, so it carries nothing.
 *
 * <p>The cells are read once per version of the miniature; a miniature placed, broken or rebuilt
 * wakes the lines beside it on the next tick, once its cells are there to read. Heat does not
 * cross a miniature.
 */
public final class Miniatures {
	private Miniatures() {}

	public static final boolean AVAILABLE = FabricLoader.getInstance().isModLoaded("minicraft-justfatlard");
	private static final Identifier ID = Identifier.fromNamespaceAndPath("minicraft-justfatlard", "miniature");
	private static Block block;

	/** A way out of a miniature: the block past the face it leaves by, and what the crossing costs. */
	public record Exit(BlockPos beyond, Direction face, int cost) {}

	private record Table(long version, int[][] cost) {}

	private static final Map<Level, Map<BlockPos, Table>> TABLES = new WeakHashMap<>();
	private static final Map<Level, Set<BlockPos>> PENDING = new WeakHashMap<>();
	private static final Map<Level, Map<BlockPos, Long>> KNOWN = new WeakHashMap<>();
	private static final int WATCH = 20;

	public static boolean is(BlockState state) {
		if (!AVAILABLE) return false;
		if (block == null) block = BuiltInRegistries.BLOCK.getValue(ID);
		return state.is(block);
	}

	/** Where a signal entering this miniature by face {@code in} can come out, and at what cost. */
	public static List<Exit> exits(Level level, BlockPos pos, Direction in) {
		int[][] cost = costs(level, pos);
		if (cost == null) return List.of();
		List<Exit> exits = new ArrayList<>(2);
		for (Direction out : Direction.values()) {
			int c = cost[in.ordinal()][out.ordinal()];
			if (out != in && c >= 0) exits.add(new Exit(pos.relative(out), out, c));
		}
		return exits;
	}

	private static int[][] costs(Level level, BlockPos pos) {
		if (level.isClientSide()) return null;
		long version = MinicraftCells.version(level, pos);
		if (version == Long.MIN_VALUE) return null;
		Map<BlockPos, Table> tables;
		synchronized (TABLES) {
			tables = TABLES.computeIfAbsent(level, l -> new HashMap<>());
			Table known = tables.get(pos);
			if (known != null && known.version() == version) return known.cost();
		}
		int[][] cost = MinicraftCells.costs(level, pos);
		synchronized (TABLES) {
			tables.put(pos.immutable(), new Table(version, cost));
		}
		synchronized (KNOWN) {
			KNOWN.computeIfAbsent(level, l -> new HashMap<>()).put(pos.immutable(), version);
		}
		return cost;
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
			for (Direction dir : Direction.values()) {
				BlockPos next = pos.relative(dir);
				if (ConductiveCopper.loaded(level, next) && ConductiveCopper.isConductor(level.getBlockState(next))) NetworkWake.wake(level, next);
			}
		}
	}
}
