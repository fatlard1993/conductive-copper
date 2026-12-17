package justfatlard.conductive_copper.gametest;

import justfatlard.conductive_copper.ConductiveCopper;
import justfatlard.conductive_copper.Heat;
import justfatlard.conductive_copper.Thermostats;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A cinnabar block touching metal that reads Hot gives the copper on its far side full strength,
 * and goes off when the metal cools.
 *
 * <ul>
 * <li>Beside copper touching magma: on, its far copper at 15, Block Tip "Thermostat, on".
 * <li>Beside copper far along a run from the magma, warm but not Hot: off, its far copper dead.
 * <li>The magma taken away: the first one goes off and its copper dies.
 * </ul>
 *
 * <p>Full level only.
 */
public final class CinnabarThermostat implements FabricClientGameTest {
	private static final BlockState COPPER = Blocks.COPPER_BLOCK.waxed().unaffected().defaultBlockState();
	private static final int RUN = 6;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equals(System.getProperty("pandorical.test.level", "smoke"))) return;

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			BlockPos spawn = server.computeOnServer(s -> connection.getServerPlayer().blockPosition());
			// Magma at the west end of each lane.
			BlockPos near = new BlockPos(spawn.getX() - 4, 200, spawn.getZ() - 4), far = near.south(4);
			BlockPos nearMetal = near.east(1), nearStat = near.east(2), nearOut = near.east(3);
			BlockPos farMetal = far.east(RUN), farStat = far.east(RUN + 1), farOut = far.east(RUN + 2);

			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withSuppressedOutput(), "weather clear");
				for (int x = -1; x <= RUN + 4; x++) for (int z = -2; z <= 6; z++) for (int y = -1; y <= 2; y++) {
					level.setBlockAndUpdate(near.offset(x, y, z), (y == -1 ? Blocks.STONE : Blocks.AIR).defaultBlockState());
				}
				level.setBlockAndUpdate(near, Blocks.MAGMA_BLOCK.defaultBlockState());
				level.setBlockAndUpdate(nearMetal, COPPER);
				level.setBlockAndUpdate(nearStat, Blocks.CINNABAR.defaultBlockState());
				level.setBlockAndUpdate(nearOut, COPPER);
				level.setBlockAndUpdate(far, Blocks.MAGMA_BLOCK.defaultBlockState());
				for (int x = 1; x <= RUN; x++) level.setBlockAndUpdate(far.east(x), COPPER);
				level.setBlockAndUpdate(farStat, Blocks.CINNABAR.defaultBlockState());
				level.setBlockAndUpdate(farOut, COPPER);
			});
			context.waitTicks(30);

			int nearHeat = heat(server, nearMetal), farHeat = heat(server, farMetal);
			check(nearHeat >= Heat.HOT, "copper touching magma reads " + nearHeat + ", not Hot: the lane is wrong");
			check(farHeat < Heat.HOT && farHeat >= Heat.WARM, "copper " + RUN + " along from magma reads " + farHeat + ", not warm and short of Hot: the lane is wrong");

			check(signal(server, nearOut) == 15, "cinnabar beside Hot copper gave the copper past it " + signal(server, nearOut) + ", not 15");
			check("Thermostat, on".equals(label(server, nearStat)), "Block Tip reads \"" + label(server, nearStat) + "\" for cinnabar beside Hot copper");
			check(signal(server, farOut) == 0, "cinnabar beside copper at " + farHeat + " switched on: its far copper carries " + signal(server, farOut));
			check("Thermostat, off".equals(label(server, farStat)), "Block Tip reads \"" + label(server, farStat) + "\" for cinnabar beside warm copper");

			server.runOnServer(s -> s.overworld().setBlockAndUpdate(near, Blocks.STONE.defaultBlockState()));
			context.waitTicks(30);
			check(signal(server, nearOut) == 0, "cinnabar stayed on after its copper's magma was taken away: " + signal(server, nearOut));
			check("Thermostat, off".equals(label(server, nearStat)), "Block Tip reads \"" + label(server, nearStat) + "\" for cinnabar beside cooled copper");
		}
		context.waitTicks(10);
	}

	private static int heat(TestServerContext server, BlockPos pos) {
		return server.computeOnServer(s -> Heat.at(s.overworld(), pos));
	}

	private static String label(TestServerContext server, BlockPos pos) {
		return server.computeOnServer(s -> Thermostats.describe(s.overworld(), pos, s.overworld().getBlockState(pos)));
	}

	private static int signal(TestServerContext server, BlockPos pos) {
		return server.computeOnServer(s -> ConductiveCopper.signalAt(s.overworld(), pos));
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
