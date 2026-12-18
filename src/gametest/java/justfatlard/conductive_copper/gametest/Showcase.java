package justfatlard.conductive_copper.gametest;

import justfatlard.pandorical.gametest.Pictures;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

/**
 * The picture for the readme and the mod page: a lever on the floor, a line of copper up the face
 * of a wall and along its top, and the lamp at the far end lit by it, where dust could not climb.
 */
public final class Showcase implements FabricClientGameTest {
	private static final long SEED = 20261218L;
	private static final Block COPPER = Blocks.COPPER_BLOCK.weathering().unaffected();

	@Override
	public void runTest(ClientGameTestContext context) {
		// Only a picture comes of this, so without -Ppictures its world is not built at all.
		if (!Pictures.wanted()) return;
		try (TestSingleplayerContext world = Pictures.world(context, SEED)) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			Pictures.stage(context, server, Pictures.AFTERNOON);

			BlockPos at = server.computeOnServer(s -> {
				BlockPos spawn = connection.getServerPlayer().blockPosition();
				BlockPos ground = Pictures.dryGround(s.overworld(), spawn.getX(), spawn.getZ(), 24);
				if (ground != null) Pictures.clearAround(s.overworld(), ground, 9, 10);
				return ground;
			});
			if (at == null) throw new AssertionError("no dry ground near spawn");

			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (BlockPos pos : BlockPos.betweenClosed(at.offset(-6, -1, -3), at.offset(6, -1, 8))) {
					level.setBlockAndUpdate(pos, Blocks.STONE_BRICKS.defaultBlockState());
				}
				for (BlockPos pos : BlockPos.betweenClosed(at.offset(-6, 0, -3), at.offset(6, 7, 8))) {
					level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
				}
				// A wall four high to climb.
				for (BlockPos pos : BlockPos.betweenClosed(at.offset(-5, 0, -1), at.offset(5, 3, -2))) {
					level.setBlockAndUpdate(pos, Blocks.STONE_BRICKS.defaultBlockState());
				}
				level.setBlockAndUpdate(at.offset(-1, 0, 0), Blocks.LEVER.defaultBlockState()
					.setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR));
				// Up the face of the wall, and back along its top to the lamp.
				for (int y = 0; y <= 4; y++) level.setBlockAndUpdate(at.offset(-2, y, 0), COPPER.defaultBlockState());
				for (int x = -2; x <= 1; x++) level.setBlockAndUpdate(at.offset(x, 4, -1), COPPER.defaultBlockState());
				level.setBlockAndUpdate(at.offset(2, 4, -1), Blocks.REDSTONE_LAMP.defaultBlockState());
			});
			context.waitTicks(8);
			server.runOnServer(s -> {
				BlockPos lever = at.offset(-1, 0, 0);
				s.overworld().setBlockAndUpdate(lever, s.overworld().getBlockState(lever).cycle(BlockStateProperties.POWERED));
			});
			context.waitTicks(8);
			boolean lit = server.computeOnServer(s -> s.overworld().getBlockState(at.offset(2, 4, -1)).getValue(BlockStateProperties.LIT));
			if (!lit) throw new AssertionError("the lever did not light the lamp up the copper");

			Vec3 target = Vec3.atCenterOf(at).add(-0.5, 1.8, -0.5);
			Pictures.look(server, Vec3.atBottomCenterOf(at).add(2.2, 0.2, 6.0), target);
			Pictures.shoot(context, connection, "copper-climbs");
		}
	}
}
