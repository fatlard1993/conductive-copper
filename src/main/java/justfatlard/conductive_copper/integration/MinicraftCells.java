package justfatlard.conductive_copper.integration;

import justfatlard.conductive_copper.ConductiveCopper;
import justfatlard.minicraft.MiniatureBlockEntity;
import justfatlard.minicraft.api.MinicraftApi;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Arrays;
import java.util.Optional;
import java.util.PriorityQueue;

/** The part of {@link Miniatures} that names Minicraft's classes, loaded only when it is installed. */
final class MinicraftCells {
	private MinicraftCells() {}

	/** The miniature's version, or {@code Long.MIN_VALUE} if no miniature stands here. */
	static long version(Level level, BlockPos pos) {
		return level.getBlockEntity(pos) instanceof MiniatureBlockEntity miniature ? miniature.version() : Long.MIN_VALUE;
	}

	/**
	 * What a signal pays to cross from each face to each other face, -1 where no conductor cells
	 * join them: the cheapest path of face-touching conductor cells, each costing its block's
	 * resistance, the sum shrunk by the grid's size and rounded.
	 */
	static int[][] costs(Level level, BlockPos pos) {
		int[][] cost = new int[6][6];
		for (int[] row : cost) Arrays.fill(row, -1);
		Optional<MinicraftApi.Cells> read = MinicraftApi.cells(level, pos);
		if (read.isEmpty() || read.get().chip()) return cost;
		MinicraftApi.Cells cells = read.get();
		int n = cells.size();

		int[] price = new int[n * n * n];
		for (int y = 0; y < n; y++) for (int z = 0; z < n; z++) for (int x = 0; x < n; x++) {
			price[(y * n + z) * n + x] = price(cells.at(x, y, z));
		}

		for (Direction in : Direction.values()) {
			int[] dist = new int[price.length];
			Arrays.fill(dist, Integer.MAX_VALUE);
			PriorityQueue<int[]> queue = new PriorityQueue<>((a, b) -> Integer.compare(a[1], b[1]));
			for (int i = 0; i < price.length; i++) {
				if (price[i] >= 0 && onFace(i, n, in)) {
					dist[i] = price[i];
					queue.add(new int[] {i, price[i]});
				}
			}
			while (!queue.isEmpty()) {
				int[] at = queue.poll();
				if (at[1] > dist[at[0]]) continue;
				int x = at[0] % n, z = (at[0] / n) % n, y = at[0] / (n * n);
				for (Direction dir : Direction.values()) {
					int nx = x + dir.getStepX(), ny = y + dir.getStepY(), nz = z + dir.getStepZ();
					if (nx < 0 || ny < 0 || nz < 0 || nx >= n || ny >= n || nz >= n) continue;
					int next = (ny * n + nz) * n + nx;
					if (price[next] < 0 || at[1] + price[next] >= dist[next]) continue;
					dist[next] = at[1] + price[next];
					queue.add(new int[] {next, dist[next]});
				}
			}
			for (Direction out : Direction.values()) {
				if (out == in) continue;
				int best = Integer.MAX_VALUE;
				for (int i = 0; i < price.length; i++) {
					if (dist[i] != Integer.MAX_VALUE && onFace(i, n, out)) best = Math.min(best, dist[i]);
				}
				if (best != Integer.MAX_VALUE) cost[in.ordinal()][out.ordinal()] = Math.round((float) best / n);
			}
		}
		return cost;
	}

	/** A cell's resistance, or -1 if it carries nothing. A diode needs a whole block to point. */
	private static int price(BlockState state) {
		if (!ConductiveCopper.isConductor(state.getBlock()) || ConductiveCopper.isRod(state)) return -1;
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
