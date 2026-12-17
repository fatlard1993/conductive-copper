package justfatlard.conductive_copper.gametest;

import justfatlard.minicraft.Main;
import justfatlard.minicraft.Miniature;
import justfatlard.minicraft.MiniatureBlockEntity;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/**
 * A four-core cable: a breakout miniature gathering four lines from four faces into four cores,
 * each wrapped in its own colour of wool; two cable miniatures carrying the four cores in another
 * order; and a breakout sending them out to four faces again. Each line arrives only at the face
 * of its own colour.
 *
 * <p>Full level only.
 */
public final class MiniatureCable implements FabricClientGameTest {

	private static final int N = 8;
	private static final int SETTLE = 10;
	private static final int GLASS = 1, RED = 2, YELLOW = 3, GREEN = 4, BLUE = 5, COPPER = 6;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equals(System.getProperty("pandorical.test.level", "smoke"))) return;

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			BlockPos spawn = server.computeOnServer(s -> connection.getServerPlayer().blockPosition());
			BlockPos origin = new BlockPos(spawn.getX() - 6, 200, spawn.getZ() - 6);
			BlockPos in = origin.offset(2, 0, 3), out = in.east(3);

			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (int x = -2; x <= 10; x++) for (int z = -2; z <= 8; z++) for (int y = -1; y <= 4; y++) {
					level.setBlockAndUpdate(origin.offset(x, y, z), (y == -1 ? Blocks.STONE : Blocks.AIR).defaultBlockState());
				}
				place(level, in, breakout(false));
				place(level, in.east(1), cable());
				place(level, in.east(2), cable());
				place(level, out, breakout(true));
				for (Direction dir : new Direction[] {Direction.NORTH, Direction.SOUTH, Direction.UP, Direction.WEST}) {
					level.setBlockAndUpdate(in.relative(dir), copper());
				}
				for (Direction dir : new Direction[] {Direction.NORTH, Direction.SOUTH, Direction.UP, Direction.EAST}) {
					level.setBlockAndUpdate(out.relative(dir), copper());
					level.setBlockAndUpdate(out.relative(dir, 2), Blocks.REDSTONE_LAMP.defaultBlockState());
				}
				// Red, gathered from the north, alone fed.
				level.setBlockAndUpdate(in.north(2), Blocks.REDSTONE_BLOCK.defaultBlockState());
			});
			context.waitTicks(SETTLE);
			check(lit(server, out.north(2)), "the red line, fed in from the north, did not come out at the north");
			check(!lit(server, out.south(2)) && !lit(server, out.above(2)) && !lit(server, out.east(2)),
				"the red line came out on a face of another colour: south " + lit(server, out.south(2))
					+ ", up " + lit(server, out.above(2)) + ", east " + lit(server, out.east(2)));

			// Yellow, gathered from the west, fed as well: it comes out east, and nothing else changes.
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(in.west(2), Blocks.REDSTONE_BLOCK.defaultBlockState()));
			context.waitTicks(SETTLE);
			check(lit(server, out.east(2)) && lit(server, out.north(2)), "the yellow line did not come out at the east beside the red");
			check(!lit(server, out.south(2)) && !lit(server, out.above(2)), "feeding yellow lit blue or green");
		}
		context.waitTicks(10);
	}

	/**
	 * Gathers yellow from the west, red from the north, blue from the south and green from above,
	 * and gives each out at the east, cores two cells apart so none touches another. Mirrored, it
	 * takes them all in at the west and gives them out to those faces.
	 */
	private static ItemStack breakout(boolean mirrored) {
		List<int[]> yellow = new ArrayList<>(), red = new ArrayList<>(), blue = new ArrayList<>(), green = new ArrayList<>();
		for (int x = 0; x < N; x++) yellow.add(new int[] {x, 1, 1});
		for (int z = 0; z <= 5; z++) red.add(new int[] {4, 3, z});
		for (int x = 4; x < N; x++) red.add(new int[] {x, 3, 5});
		for (int z = 3; z < N; z++) blue.add(new int[] {2, 5, z});
		for (int x = 2; x < N; x++) blue.add(new int[] {x, 5, 3});
		for (int y = 3; y < N; y++) green.add(new int[] {6, y, 1});
		green.add(new int[] {7, 3, 1});
		byte[] cells = new byte[N * N * N];
		java.util.Arrays.fill(cells, (byte) GLASS);
		core(cells, yellow, YELLOW, mirrored);
		core(cells, red, RED, mirrored);
		core(cells, blue, BLUE, mirrored);
		core(cells, green, GREEN, mirrored);
		return miniature(cells);
	}

	/** Four straight cores west to east, the colours in another order than the breakouts give them. */
	private static ItemStack cable() {
		byte[] cells = new byte[N * N * N];
		java.util.Arrays.fill(cells, (byte) GLASS);
		int[][] spots = {{1, 1, RED}, {1, 5, YELLOW}, {5, 1, BLUE}, {5, 5, GREEN}};
		for (int[] spot : spots) {
			List<int[]> run = new ArrayList<>();
			for (int x = 0; x < N; x++) run.add(new int[] {x, spot[0], spot[1]});
			core(cells, run, spot[2], false);
		}
		return miniature(cells);
	}

	/** A copper core along these cells, sleeved in wool of this colour wherever it is not copper. */
	private static void core(byte[] cells, List<int[]> run, int colour, boolean mirrored) {
		for (int[] cell : run) {
			int x = mirrored ? N - 1 - cell[0] : cell[0];
			for (Direction dir : Direction.values()) {
				int sx = x + dir.getStepX(), sy = cell[1] + dir.getStepY(), sz = cell[2] + dir.getStepZ();
				if (sx < 0 || sy < 0 || sz < 0 || sx >= N || sy >= N || sz >= N) continue;
				int i = (sy * N + sz) * N + sx;
				if (cells[i] != COPPER) cells[i] = (byte) colour;
			}
		}
		for (int[] cell : run) {
			int x = mirrored ? N - 1 - cell[0] : cell[0];
			cells[(cell[1] * N + cell[2]) * N + x] = COPPER;
		}
	}

	private static ItemStack miniature(byte[] cells) {
		return new Miniature(N, List.of(
			Blocks.GLASS.defaultBlockState(),
			Blocks.WOOL.red().defaultBlockState(),
			Blocks.WOOL.yellow().defaultBlockState(),
			Blocks.WOOL.green().defaultBlockState(),
			Blocks.WOOL.blue().defaultBlockState(),
			copper()), cells).toItem();
	}

	private static BlockState copper() {
		return Blocks.COPPER_BLOCK.waxed().unaffected().defaultBlockState();
	}

	private static void place(ServerLevel level, BlockPos pos, ItemStack miniature) {
		level.setBlockAndUpdate(pos, Main.MINIATURE.defaultBlockState());
		if (level.getBlockEntity(pos) instanceof MiniatureBlockEntity entity) entity.applyComponentsFromItemStack(miniature);
	}

	private static boolean lit(TestServerContext server, BlockPos lamp) {
		return server.computeOnServer(s -> s.overworld().getBlockState(lamp).getValue(RedstoneLampBlock.LIT));
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
