package justfatlard.conductive_copper.gametest;

import justfatlard.conductive_copper.ConductiveCopper;
import justfatlard.conductive_copper.NetworkWake;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * A copper line that runs to the edge of the loaded world stops there: reading what carries its
 * signal, or waking it, never loads the chunk beyond.
 *
 * <p>Everything happens inside one server task, so nothing but the walk itself can load that
 * chunk between finding the edge and looking at it again. The line is set down without neighbour
 * or shape updates, so vanilla's own updates do not reach over the edge first: a shape update
 * reads every block beside the one placed, and the one beside the line's end is past the edge.
 * Full level only.
 */
public final class LoadedEdge implements FabricClientGameTest {

	private static final Block COPPER = Blocks.COPPER_BLOCK.weathering().unaffected();

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equals(System.getProperty("pandorical.test.level", "smoke"))) return;

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			context.waitTicks(40);

			String failure = server.computeOnServer(s -> {
				ServerLevel level = s.overworld();
				BlockPos spawn = connection.getServerPlayer().blockPosition();
				int y = 200;
				// The first column east of the player whose chunk is not loaded.
				int x = spawn.getX();
				while (level.hasChunkAt(new BlockPos(x, y, spawn.getZ()))) x += 16;
				x = (x >> 4) << 4;
				BlockPos beyond = new BlockPos(x, y, spawn.getZ());
				BlockPos last = beyond.west();
				if (!level.hasChunkAt(last)) return "could not find the edge of the loaded world";

				int quietly = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
				for (int i = 0; i < 6; i++) level.setBlock(last.west(i), COPPER.defaultBlockState(), quietly);
				level.setBlock(last.west(6), Blocks.REDSTONE_BLOCK.defaultBlockState(), quietly);
				if (level.hasChunkAt(beyond)) return "setting the line down loaded the chunk past its end";

				ConductiveCopper.signalAt(level, last.west(5));
				if (level.hasChunkAt(beyond)) return "reading the line's signal loaded the chunk past its end";
				ConductiveCopper.signalAt(level, last);
				if (level.hasChunkAt(beyond)) return "reading the signal at the line's end loaded the chunk past it";
				NetworkWake.wake(level, last);
				if (level.hasChunkAt(beyond)) return "waking the line loaded the chunk past its end";
				return null;
			});
			if (failure != null) throw new AssertionError(failure);
		}
		context.waitTicks(10);
	}
}
