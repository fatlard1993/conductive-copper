package justfatlard.conductive_copper.integration;

import justfatlard.conductive_copper.ConductiveCopper;
import justfatlard.minicraft.MiniatureBlockEntity;
import justfatlard.minicraft.api.MinicraftApi;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.PriorityQueue;

/** The part of {@link Miniatures} that names Minicraft's classes, loaded only when it is installed. */
final class MinicraftCells {
	private MinicraftCells() {}

	/** Clears every iron chain cell from the miniature: its fuse blown. How many went. */
	static int blow(net.minecraft.server.level.ServerLevel level, BlockPos pos) {
		return MinicraftApi.removeCells(level, pos, state -> state.is(net.minecraft.world.level.block.Blocks.IRON_CHAIN));
	}

	/** Clears the iron chain cell at x, y, z of the miniature's world frame: eaten by a cell. */
	static boolean eat(net.minecraft.server.level.ServerLevel level, BlockPos pos, int x, int y, int z) {
		return MinicraftApi.removeCell(level, pos, x, y, z, state -> state.is(net.minecraft.world.level.block.Blocks.IRON_CHAIN));
	}

	/** The miniature's version, or {@code Long.MIN_VALUE} if no miniature stands here. */
	static long version(Level level, BlockPos pos) {
		return level.getBlockEntity(pos) instanceof MiniatureBlockEntity miniature ? miniature.version() : Long.MIN_VALUE;
	}

	/** Gives comparators beside a capacitor part its charge. */
	static void readComparator() {
		MinicraftApi.readComparator(Miniatures::comparator);
	}

	static void comparatorChanged(Level level, BlockPos pos) {
		MinicraftApi.comparatorChanged(level, pos);
	}

	/**
	 * The miniature's cores: each set of touching conductor cells, the wool colour wrapping it, and
	 * what a signal pays to cross it from each face to each other face, -1 where the core has no
	 * pins on both. A crossing costs the cheapest path through the core's cells, each costing its
	 * block's resistance, the sum shrunk by the grid's size and rounded. With them, the devices
	 * built among them ({@link #devices}).
	 */
	static Miniatures.Parts cores(Level level, BlockPos pos) {
		Optional<MinicraftApi.Cells> read = MinicraftApi.cells(level, pos);
		if (read.isEmpty() || read.get().chip()) return Miniatures.Parts.NONE;
		MinicraftApi.Cells cells = read.get();
		int n = cells.size();

		BlockState[] state = new BlockState[n * n * n];
		int[] price = new int[state.length];
		for (int y = 0; y < n; y++) for (int z = 0; z < n; z++) for (int x = 0; x < n; x++) {
			int i = (y * n + z) * n + x;
			state[i] = cells.at(x, y, z);
			price[i] = price(state[i]);
		}

		int[] core = new int[state.length];
		Arrays.fill(core, -1);
		record Found(Block colour, boolean[] pins, boolean fuse, int heat, List<Integer> members) {}
		List<Found> found = new ArrayList<>();
		for (int seed = 0; seed < state.length; seed++) {
			if (price[seed] < 0 || core[seed] >= 0) continue;
			int id = found.size();
			List<Integer> members = new ArrayList<>();
			Map<Block, Integer> wrap = new HashMap<>();
			ArrayDeque<Integer> frontier = new ArrayDeque<>();
			core[seed] = id;
			frontier.add(seed);
			while (!frontier.isEmpty()) {
				int i = frontier.poll();
				members.add(i);
				for (Direction dir : Direction.values()) {
					int next = step(i, n, dir);
					if (next < 0) continue;
					if (price[next] >= 0 && joined(state[i], state[next], dir)) {
						if (core[next] < 0) {
							core[next] = id;
							frontier.add(next);
						}
					} else if (price[next] < 0 && state[next].is(BlockTags.WOOL)) {
						wrap.merge(state[next].getBlock(), 1, Integer::sum);
					}
				}
			}
			Block colour = wrap.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);
			boolean fuse = members.stream().anyMatch(i -> state[i].is(net.minecraft.world.level.block.Blocks.IRON_CHAIN));
			boolean[] pins = new boolean[6];
			for (int i : members) for (Direction face : Direction.values()) {
				if (onFace(i, n, face) && ConductiveCopper.isConductor(state[i], face)) pins[face.ordinal()] = true;
			}
			// Heat crosses a core of metal that all carries it, as slowly as its slowest metal: none through gold or carbon.
			int heat = 0;
			for (int i : members) {
				int loss = justfatlard.conductive_copper.Heat.loss(state[i]);
				heat = loss < 0 || heat < 0 ? -1 : Math.max(heat, loss);
			}
			found.add(new Found(colour, pins, fuse, heat, members));
		}

		List<Miniatures.Device> devices = devices(state, core, n);
		int[] deviceOf = new int[found.size()];
		Arrays.fill(deviceOf, -1);
		for (int d = 0; d < devices.size(); d++) for (int c : devices.get(d).cores()) deviceOf[c] = d;
		List<Miniatures.Core> cores = new ArrayList<>();
		for (int c = 0; c < found.size(); c++) {
			Found f = found.get(c);
			boolean wall = deviceOf[c] >= 0 && devices.get(deviceOf[c]).coil();
			int[][] cost = crossings(f.members(), state, price, n);
			// A coil's ring is a wall, as at full size: nothing crosses it as copper.
			if (wall) for (int[] row : cost) Arrays.fill(row, -1);
			cores.add(new Miniatures.Core(f.colour(), f.pins(), f.fuse(), f.heat(), cost, deviceOf[c], wall));
		}
		return new Miniatures.Parts(cores, devices);
	}

	/**
	 * The capacitors, coils, galvanic cells and gates built of the cells, as they are built of
	 * blocks. A capacitor is filling, glass or terracotta but not wool, which wraps every core, with
	 * a full copper cell of one core on one side and of another core opposite, the capacity each cell
	 * of filling holds shrunk by the grid's size, as a thinner gap over a smaller plate holds area
	 * over gap. A coil is a core of copper ringing an iron block cell on all four sides; its turns are
	 * how many iron cells it rings. Coils whose iron cells are on one column of iron cells are
	 * coupled, as two coils on one column of iron blocks are. A galvanic cell is a still water cell
	 * with potent sulfur, an iron chain and a core's copper all touching it; a core that is already a
	 * plate or a ring is not also a cell's. A gate is a quartz pillar cell with a separate core at
	 * each end of its axis and a third at a side.
	 */
	private static List<Miniatures.Device> devices(BlockState[] state, int[] core, int n) {
		List<Miniatures.Device> devices = new ArrayList<>();
		Map<Long, Integer> held = new java.util.LinkedHashMap<>();
		for (int i = 0; i < state.length; i++) {
			int holds = justfatlard.conductive_copper.Capacitors.holds(state[i]);
			// Wool is what wraps every core in a miniature, so there it insulates and holds nothing.
			if (holds <= 0 || price(state[i]) >= 0 || state[i].is(BlockTags.WOOL)) continue;
			for (Direction dir : new Direction[] {Direction.EAST, Direction.UP, Direction.SOUTH}) {
				int a = step(i, n, dir.getOpposite()), b = step(i, n, dir);
				if (a < 0 || b < 0 || core[a] < 0 || core[b] < 0 || core[a] == core[b]) continue;
				if (!plate(state[a]) || !plate(state[b])) continue;
				long pair = (long) Math.min(core[a], core[b]) << 32 | Math.max(core[a], core[b]);
				held.merge(pair, holds, Integer::sum);
			}
		}
		for (Map.Entry<Long, Integer> pair : held.entrySet()) {
			int capacity = Math.max(1, Math.round((float) pair.getValue() / n));
			devices.add(new Miniatures.Device(Miniatures.Kind.CAPACITOR, new int[] {(int) (pair.getKey() >> 32), (int) (long) pair.getKey()}, capacity, 0, -1, new int[0]));
		}

		// Iron cells, each with the column of iron cells it stands in.
		Map<Integer, Integer> turns = new HashMap<>(), column = new HashMap<>();
		for (int i = 0; i < state.length; i++) {
			if (!state[i].is(net.minecraft.world.level.block.Blocks.IRON_BLOCK)) continue;
			int ring = -1;
			boolean ringed = true;
			for (Direction dir : Direction.Plane.HORIZONTAL) {
				int side = step(i, n, dir);
				if (side < 0 || core[side] < 0 || !copper(state[side]) || (ring >= 0 && core[side] != ring)) {
					ringed = false;
					break;
				}
				ring = core[side];
			}
			if (!ringed) continue;
			turns.merge(ring, 1, Integer::sum);
			int bottom = i;
			while (step(bottom, n, Direction.DOWN) >= 0 && state[step(bottom, n, Direction.DOWN)].is(net.minecraft.world.level.block.Blocks.IRON_BLOCK)) bottom = step(bottom, n, Direction.DOWN);
			column.putIfAbsent(ring, bottom);
		}
		for (Map.Entry<Integer, Integer> coil : turns.entrySet()) {
			// A capacitor's plate that also rings iron is a coil first: its ring is a wall.
			devices.removeIf(d -> !d.coil() && (d.cores()[0] == coil.getKey() || d.cores()[1] == coil.getKey()));
			devices.add(new Miniatures.Device(Miniatures.Kind.COIL, new int[] {coil.getKey()}, 0, coil.getValue(), column.get(coil.getKey()), new int[0]));
		}

		Map<Integer, java.util.TreeSet<Integer>> dipped = new java.util.LinkedHashMap<>();
		for (int i = 0; i < state.length; i++) {
			if (!state[i].is(net.minecraft.world.level.block.Blocks.WATER) || !state[i].getFluidState().isSource()) continue;
			boolean sulfur = false;
			int electrode = -1;
			List<Integer> chains = new ArrayList<>();
			for (Direction dir : Direction.values()) {
				int side = step(i, n, dir);
				if (side < 0) continue;
				sulfur |= state[side].is(net.minecraft.world.level.block.Blocks.POTENT_SULFUR);
				if (state[side].is(net.minecraft.world.level.block.Blocks.IRON_CHAIN)) chains.add(side);
				if (core[side] >= 0 && justfatlard.conductive_copper.Cells.isCopper(state[side])) electrode = core[side];
			}
			if (sulfur && electrode >= 0 && !chains.isEmpty()) dipped.computeIfAbsent(electrode, k -> new java.util.TreeSet<>()).addAll(chains);
		}
		for (Map.Entry<Integer, java.util.TreeSet<Integer>> cell : dipped.entrySet()) {
			int electrode = cell.getKey();
			if (devices.stream().anyMatch(d -> Arrays.stream(d.cores()).anyMatch(c -> c == electrode))) continue;
			int[] iron = cell.getValue().stream().mapToInt(i -> i % n | i / (n * n) << 8 | (i / n) % n << 16).toArray();
			devices.add(new Miniatures.Device(Miniatures.Kind.CELL, new int[] {electrode}, 0, 0, -1, iron));
		}

		// Quartz gates: a quartz pillar cell with a separate core at each end and a third at a side.
		for (int i = 0; i < state.length; i++) {
			if (!state[i].is(net.minecraft.world.level.block.Blocks.QUARTZ_PILLAR)) continue;
			Direction.Axis axis = state[i].getValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS);
			int a = step(i, n, Direction.fromAxisAndDirection(axis, Direction.AxisDirection.NEGATIVE));
			int b = step(i, n, Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE));
			if (a < 0 || b < 0 || core[a] < 0 || core[b] < 0 || core[a] == core[b]) continue;
			int control = -1;
			for (Direction side : Direction.values()) {
				int s = step(i, n, side);
				if (side.getAxis() != axis && s >= 0 && core[s] >= 0 && core[s] != core[a] && core[s] != core[b]) control = core[s];
			}
			int[] gate = {core[a], core[b], control};
			if (control < 0 || devices.stream().anyMatch(d -> Arrays.stream(d.cores()).anyMatch(c -> c == gate[0] || c == gate[1] || c == gate[2]))) continue;
			devices.add(new Miniatures.Device(Miniatures.Kind.GATE, gate, 0, 0, -1, new int[0]));
		}
		return devices;
	}

	private static boolean plate(BlockState state) {
		return ConductiveCopper.isConductor(state) && !ConductiveCopper.isWater(state) && !ConductiveCopper.isRod(state)
			&& ConductiveCopper.copperEighths(state) == 0xFF;
	}

	private static boolean copper(BlockState state) {
		return ConductiveCopper.isConductor(state) && !ConductiveCopper.isWater(state)
			&& justfatlard.conductive_copper.Heat.loss(state) == justfatlard.conductive_copper.Heat.COPPER_LOSS;
	}

	/**
	 * Costs a walk pays from the reader's side to the source's: so a lightning rod cell in a core
	 * lets it step only as a rod block does, and the costs are one way where a rod is.
	 */
	private static int[][] crossings(List<Integer> members, BlockState[] state, int[] price, int n) {
		int[][] cost = new int[6][6];
		for (int[] row : cost) Arrays.fill(row, -1);
		for (Direction in : Direction.values()) {
			Map<Integer, Integer> dist = new HashMap<>();
			PriorityQueue<int[]> queue = new PriorityQueue<>((a, b) -> Integer.compare(a[1], b[1]));
			for (int i : members) {
				if (onFace(i, n, in) && ConductiveCopper.isConductor(state[i], in)) {
					dist.put(i, price[i]);
					queue.add(new int[] {i, price[i]});
				}
			}
			if (queue.isEmpty()) continue;
			while (!queue.isEmpty()) {
				int[] at = queue.poll();
				if (at[1] > dist.get(at[0])) continue;
				for (Direction dir : Direction.values()) {
					int next = step(at[0], n, dir);
					if (next < 0 || price[next] < 0 || !joined(state[at[0]], state[next], dir)) continue;
					if (!ConductiveCopper.diodeAllows(state[at[0]], state[next], dir)) continue;
					int through = at[1] + price[next];
					if (through >= dist.getOrDefault(next, Integer.MAX_VALUE)) continue;
					dist.put(next, through);
					queue.add(new int[] {next, through});
				}
			}
			for (Direction out : Direction.values()) {
				if (out == in) continue;
				int best = Integer.MAX_VALUE;
				for (Map.Entry<Integer, Integer> reached : dist.entrySet()) {
					if (onFace(reached.getKey(), n, out) && ConductiveCopper.isConductor(state[reached.getKey()], out)) best = Math.min(best, reached.getValue());
				}
				if (best != Integer.MAX_VALUE) cost[in.ordinal()][out.ordinal()] = Math.round((float) best / n);
			}
		}
		return cost;
	}

	/** The cell one step from cell {@code i} in this direction, or -1 past the grid. */
	private static int step(int i, int n, Direction dir) {
		int x = i % n + dir.getStepX(), z = (i / n) % n + dir.getStepZ(), y = i / (n * n) + dir.getStepY();
		if (x < 0 || y < 0 || z < 0 || x >= n || y >= n || z >= n) return -1;
		return (y * n + z) * n + x;
	}

	/** Whether two touching conductor cells carry between them: a rod only along its length. */
	private static boolean joined(BlockState here, BlockState there, Direction dir) {
		return ConductiveCopper.isConductor(here, dir) && ConductiveCopper.isConductor(there, dir.getOpposite());
	}

	/** A cell's resistance, or -1 if it carries nothing. */
	private static int price(BlockState state) {
		if (!ConductiveCopper.isConductor(state.getBlock())) return -1;
		int resistance = ConductiveCopper.getResistance(state);
		return resistance == Integer.MAX_VALUE ? -1 : resistance;
	}

	private static boolean onFace(int i, int n, Direction face) {
		int x = i % n, z = (i / n) % n, y = i / (n * n);
		return switch (face) {
			case DOWN -> y == 0;
			case UP -> y == n - 1;
			case NORTH -> z == 0;
			case SOUTH -> z == n - 1;
			case WEST -> x == 0;
			case EAST -> x == n - 1;
		};
	}
}
