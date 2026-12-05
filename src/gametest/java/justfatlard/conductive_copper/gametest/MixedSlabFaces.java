package justfatlard.conductive_copper.gametest;

import justfatlard.mixed_slabs.Main;
import justfatlard.mixed_slabs.MixedSignal;
import justfatlard.mixed_slabs.SlabPalette;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * Copper built into a mixed slab conducts across the faces the copper half touches, and not across
 * the face the other half covers: copper under stone carries a signal down and sideways, never up.
 * Water in a topper's gap is no different, and a lever standing on the copper powers it.
 *
 * <p>Full level only, built in the sky over the spawn like the other lanes.
 */
public final class MixedSlabFaces implements FabricClientGameTest {

	private static final int SETTLE = 8;
	private static final Block COPPER = Blocks.COPPER_BLOCK.weathering().unaffected();
	private static final Block CUT_COPPER_SLAB = Blocks.CUT_COPPER_SLAB.weathering().unaffected();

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
				for (int x = -1; x <= 10; x++) for (int z = -1; z <= 10; z++) {
					level.setBlockAndUpdate(origin.offset(x, -1, z), Blocks.STONE.defaultBlockState());
					for (int y = 0; y <= 2; y++) level.setBlockAndUpdate(origin.offset(x, y, z), Blocks.AIR.defaultBlockState());
				}
			});
			context.waitTicks(SETTLE);

			// A redstone block sitting on the stone top of copper-under-stone does not reach the copper.
			BlockPos a = origin;
			lane(server, a, copperUnder(Blocks.SMOOTH_STONE_SLAB));
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(a.above(), Blocks.REDSTONE_BLOCK.defaultBlockState()));
			context.waitTicks(SETTLE);
			check(!lit(server, a.east(2)), "a redstone block on the stone top of a copper-under-stone slab powered the copper");

			// The same block beside it does: the copper half touches every side.
			BlockPos b = origin.south(3);
			lane(server, b, copperUnder(Blocks.SMOOTH_STONE_SLAB));
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(b.west(), Blocks.REDSTONE_BLOCK.defaultBlockState()));
			context.waitTicks(SETTLE);
			check(lit(server, b.east(2)), "a redstone block beside a copper-under-stone slab did not power the copper");

			// Turned over, copper on top: the top face is copper and conducts.
			BlockPos c = origin.south(6);
			lane(server, c, stoneUnder(CUT_COPPER_SLAB));
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(c.above(), Blocks.REDSTONE_BLOCK.defaultBlockState()));
			context.waitTicks(SETTLE);
			check(lit(server, c.east(2)), "a redstone block on the copper top of a mixed slab did not power the copper");

			// And the other way: a powered copper line does not power dust standing on the stone top.
			BlockPos d = origin.south(9);
			lane(server, d, copperUnder(Blocks.SMOOTH_STONE_SLAB));
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(d.above(), Blocks.REDSTONE_WIRE.defaultBlockState());
				level.setBlockAndUpdate(d.east(2), Blocks.REDSTONE_BLOCK.defaultBlockState());
			});
			context.waitTicks(SETTLE);
			int onTop = server.computeOnServer(s -> s.overworld().getBlockState(d.above()).getValue(BlockStateProperties.POWER));
			check(onTop == 0, "dust on the stone top of a copper-under-stone slab read " + onTop + " from the copper below");

			// Under a waterlogged carpet the top half is water, which conducts no more than stone.
			BlockState wet = copperUnder(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.withDefaultNamespace("white_carpet"))).setValue(BlockStateProperties.WATERLOGGED, true);
			BlockPos e = origin.east(4);
			lane(server, e, wet);
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(e.above(), Blocks.REDSTONE_BLOCK.defaultBlockState()));
			context.waitTicks(SETTLE);
			check(!lit(server, e.east(2)), "a redstone block above a waterlogged copper-and-carpet slab powered the copper");
			BlockPos f = origin.east(4).south(3);
			lane(server, f, wet);
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(f.west(), Blocks.REDSTONE_BLOCK.defaultBlockState()));
			context.waitTicks(SETTLE);
			check(lit(server, f.east(2)), "a redstone block beside a waterlogged copper-and-carpet slab did not power the copper");

			// A lever standing on copper powers it, as it would the block it stood on. Held off the
			// floor: the lever also powers the block under the slab, and copper reads that too.
			BlockPos g = origin.east(4).south(6).above();
			lane(server, g, copperUnder(Blocks.LEVER));
			server.runOnServer(s -> MixedSignal.flip(s.overworld().getBlockState(g), s.overworld(), g, null));
			context.waitTicks(SETTLE);
			check(lit(server, g.east(2)), "a lever on a copper slab did not power the copper under it");
			server.runOnServer(s -> MixedSignal.flip(s.overworld().getBlockState(g), s.overworld(), g, null));
			context.waitTicks(SETTLE);
			check(!lit(server, g.east(2)), "turning the lever on a copper slab off left the lamp lit");
		}
	}

	/** The mixed slab at {@code pos}, one block of copper east of it, and a lamp after that. */
	private static void lane(TestServerContext server, BlockPos pos, BlockState mixed) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			level.setBlockAndUpdate(pos, mixed);
			level.setBlockAndUpdate(pos.east(), COPPER.defaultBlockState());
			level.setBlockAndUpdate(pos.east(2), Blocks.REDSTONE_LAMP.defaultBlockState());
		});
	}

	private static BlockState copperUnder(Block top) {
		return mixed(CUT_COPPER_SLAB, top);
	}

	private static BlockState stoneUnder(Block top) {
		return mixed(Blocks.SMOOTH_STONE_SLAB, top);
	}

	private static BlockState mixed(Block bottom, Block top) {
		BlockState state = Main.stateFor(SlabPalette.indexOf(bottom), SlabPalette.indexOf(top));
		if (state == null) throw new AssertionError("mixed slabs has no " + bottom + " under " + top);
		return state;
	}

	private static boolean lit(TestServerContext server, BlockPos pos) {
		return server.computeOnServer(s -> s.overworld().getBlockState(pos).getValue(BlockStateProperties.LIT));
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
