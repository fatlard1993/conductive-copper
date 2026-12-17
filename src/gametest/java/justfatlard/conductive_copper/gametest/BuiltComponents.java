package justfatlard.conductive_copper.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Components built from blocks that follow the rules, not crafted ones: a lightning rod in a
 * copper run passes a signal from its base to its tip and not back.
 *
 * <p>Full level only.
 */
public final class BuiltComponents implements FabricClientGameTest {

	private static final int SETTLE = 8;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equals(System.getProperty("pandorical.test.level", "smoke"))) return;

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			BlockPos spawn = server.computeOnServer(s -> connection.getServerPlayer().blockPosition());
			BlockPos origin = new BlockPos(spawn.getX() - 12, 200, spawn.getZ() - 12);

			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (int x = -2; x <= 10; x++) for (int z = -2; z <= 10; z++) for (int y = -1; y <= 2; y++) {
					level.setBlockAndUpdate(origin.offset(x, y, z), (y == -1 ? Blocks.STONE : Blocks.AIR).defaultBlockState());
				}
			});
			context.waitTicks(SETTLE);

			BlockState copper = Blocks.COPPER_BLOCK.waxed().unaffected().defaultBlockState();
			BlockState rodEast = Blocks.LIGHTNING_ROD.waxed().unaffected().defaultBlockState().setValue(DirectionalBlock.FACING, Direction.EAST);
			BlockPos forward = origin, backward = origin.south(3), direct = origin.south(6);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				// Fed at the base: redstone block, copper, rod pointing east, copper, lamp.
				level.setBlockAndUpdate(forward.east(1), copper);
				level.setBlockAndUpdate(forward.east(2), rodEast);
				level.setBlockAndUpdate(forward.east(3), copper);
				level.setBlockAndUpdate(forward.east(4), Blocks.REDSTONE_LAMP.defaultBlockState());
				level.setBlockAndUpdate(forward, Blocks.REDSTONE_BLOCK.defaultBlockState());
				// The same run fed at the tip: the lamp at the base end stays dark.
				level.setBlockAndUpdate(backward, Blocks.REDSTONE_LAMP.defaultBlockState());
				level.setBlockAndUpdate(backward.east(1), copper);
				level.setBlockAndUpdate(backward.east(2), rodEast);
				level.setBlockAndUpdate(backward.east(3), copper);
				level.setBlockAndUpdate(backward.east(4), Blocks.REDSTONE_BLOCK.defaultBlockState());
				// A rod lights a lamp straight off its tip.
				level.setBlockAndUpdate(direct.east(1), copper);
				level.setBlockAndUpdate(direct.east(2), rodEast);
				level.setBlockAndUpdate(direct.east(3), Blocks.REDSTONE_LAMP.defaultBlockState());
				level.setBlockAndUpdate(direct, Blocks.REDSTONE_BLOCK.defaultBlockState());
			});
			context.waitTicks(SETTLE);
			check(lit(server, forward.east(4)), "a lamp past a lightning rod fed at its base was dark");
			check(!lit(server, backward), "a lightning rod let a signal back from its tip to its base");
			check(lit(server, direct.east(3)), "a lamp at a lightning rod's tip was dark");
		}
		context.waitTicks(10);
	}

	private static boolean lit(TestServerContext server, BlockPos lamp) {
		return server.computeOnServer(s -> s.overworld().getBlockState(lamp).getValue(RedstoneLampBlock.LIT));
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
