package justfatlard.conductive_copper.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * Copper slabs and stairs conduct only where they have copper: a slab's empty half, air or water,
 * carries nothing, and two pieces of copper side by side join only where their copper meets.
 *
 * <p>Full level only, built in the sky over the spawn like the other lanes.
 */
public final class ShapedCopper implements FabricClientGameTest {

	private static final int SETTLE = 8;
	private static final Block COPPER = Blocks.COPPER_BLOCK.weathering().unaffected();
	private static final Block SLAB = Blocks.CUT_COPPER_SLAB.weathering().unaffected();
	private static final Block STAIRS = Blocks.CUT_COPPER_STAIRS.weathering().unaffected();

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equals(System.getProperty("pandorical.test.level", "smoke"))) return;

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			BlockPos spawn = server.computeOnServer(s -> connection.getServerPlayer().blockPosition());
			BlockPos origin = new BlockPos(spawn.getX() - 8, 200, spawn.getZ() - 8);

			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (int x = -1; x <= 12; x++) for (int z = -1; z <= 16; z++) {
					level.setBlockAndUpdate(origin.offset(x, -1, z), Blocks.STONE.defaultBlockState());
					for (int y = 0; y <= 3; y++) level.setBlockAndUpdate(origin.offset(x, y, z), Blocks.AIR.defaultBlockState());
				}
			});
			context.waitTicks(SETTLE);

			// A redstone block resting over a bottom slab's empty half does not reach it.
			BlockPos a = origin;
			lane(server, a, slab(SlabType.BOTTOM, false));
			place(server, a.above(), Blocks.REDSTONE_BLOCK.defaultBlockState());
			context.waitTicks(SETTLE);
			check(!lit(server, a.east(2)), "a redstone block over a bottom copper slab's empty half powered it");

			// The same with the half full of water, from the side, where the copper is: it does.
			BlockPos b = origin.south(3);
			lane(server, b, slab(SlabType.BOTTOM, true));
			place(server, b.west(), Blocks.REDSTONE_BLOCK.defaultBlockState());
			context.waitTicks(SETTLE);
			check(lit(server, b.east(2)), "a redstone block beside a waterlogged bottom copper slab did not power it");

			// A bottom slab beside a top slab: their copper never meets.
			BlockPos c = origin.south(6);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(c, slab(SlabType.BOTTOM, false));
				level.setBlockAndUpdate(c.east(), slab(SlabType.TOP, false));
				level.setBlockAndUpdate(c.east(2), Blocks.REDSTONE_LAMP.defaultBlockState());
				level.setBlockAndUpdate(c.west(), Blocks.REDSTONE_BLOCK.defaultBlockState());
			});
			context.waitTicks(SETTLE);
			check(!lit(server, c.east(2)), "a bottom copper slab carried a signal into the top slab beside it");

			// Two bottom slabs side by side do meet.
			BlockPos d = origin.south(9);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(d, slab(SlabType.BOTTOM, false));
				level.setBlockAndUpdate(d.east(), slab(SlabType.BOTTOM, false));
				level.setBlockAndUpdate(d.east(2), Blocks.REDSTONE_LAMP.defaultBlockState());
				level.setBlockAndUpdate(d.west(), Blocks.REDSTONE_BLOCK.defaultBlockState());
			});
			context.waitTicks(SETTLE);
			check(lit(server, d.east(2)), "two bottom copper slabs side by side did not carry a signal");

			// A block of copper stacked on a bottom slab, the empty half between them: not joined.
			BlockPos e = origin.east(6);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(e, slab(SlabType.BOTTOM, false));
				level.setBlockAndUpdate(e.above(), COPPER.defaultBlockState());
				level.setBlockAndUpdate(e.above().east(), Blocks.REDSTONE_LAMP.defaultBlockState());
				level.setBlockAndUpdate(e.west(), Blocks.REDSTONE_BLOCK.defaultBlockState());
			});
			context.waitTicks(SETTLE);
			check(!lit(server, e.above().east()), "copper stacked on a bottom slab was joined to it across the empty half");

			// A stair's step reaches its top face, so a redstone block on it does power it.
			BlockPos f = origin.east(6).south(4);
			lane(server, f, STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST));
			place(server, f.above(), Blocks.REDSTONE_BLOCK.defaultBlockState());
			context.waitTicks(SETTLE);
			check(lit(server, f.east(2)), "a redstone block on a copper stair's step did not power it");
		}
	}

	/** The piece at {@code pos}, one block of copper east of it, and a lamp after that. */
	private static void lane(TestServerContext server, BlockPos pos, BlockState piece) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			level.setBlockAndUpdate(pos, piece);
			level.setBlockAndUpdate(pos.east(), COPPER.defaultBlockState());
			level.setBlockAndUpdate(pos.east(2), Blocks.REDSTONE_LAMP.defaultBlockState());
		});
	}

	private static void place(TestServerContext server, BlockPos pos, BlockState state) {
		server.runOnServer(s -> s.overworld().setBlockAndUpdate(pos, state));
	}

	private static BlockState slab(SlabType type, boolean waterlogged) {
		return SLAB.defaultBlockState()
			.setValue(BlockStateProperties.SLAB_TYPE, type)
			.setValue(BlockStateProperties.WATERLOGGED, waterlogged);
	}

	private static boolean lit(TestServerContext server, BlockPos pos) {
		return server.computeOnServer(s -> s.overworld().getBlockState(pos).getValue(BlockStateProperties.LIT));
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
