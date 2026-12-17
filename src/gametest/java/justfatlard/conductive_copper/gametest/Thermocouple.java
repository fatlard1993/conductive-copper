package justfatlard.conductive_copper.gametest;

import justfatlard.conductive_copper.ConductiveCopper;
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
 * A thermocouple: four iron blocks between two copper blocks, black concrete in the sky beside the
 * first iron. The near copper reads the sun's warmth at its junction against the shaded far one:
 * most at noon, less in the morning, nothing at night or in the rain; the far copper nothing at
 * all. Magma at one end and blue ice at the other give the difference of the two. Copper on a run
 * of iron with no second junction reads nothing, sun or not. A lamp beside the warm junction's
 * copper lights at noon and goes out at night.
 *
 * <p>Full level only.
 */
public final class Thermocouple implements FabricClientGameTest {
	private static final int SETTLE = 8;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equals(System.getProperty("pandorical.test.level", "smoke"))) return;

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			BlockPos spawn = server.computeOnServer(s -> connection.getServerPlayer().blockPosition());
			BlockPos origin = new BlockPos(spawn.getX() - 10, 200, spawn.getZ() - 10);
			BlockState copper = Blocks.COPPER_BLOCK.waxed().unaffected().defaultBlockState(), iron = Blocks.IRON_BLOCK.defaultBlockState();
			BlockPos sun = origin, strong = origin.south(4), lone = origin.south(8);

			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (int x = -2; x <= 10; x++) for (int z = -2; z <= 10; z++) for (int y = -1; y <= 3; y++) {
					level.setBlockAndUpdate(origin.offset(x, y, z), (y == -1 ? Blocks.STONE : Blocks.AIR).defaultBlockState());
				}
				command(s, "weather clear");
				command(s, "time set noon");

				level.setBlockAndUpdate(sun, Blocks.REDSTONE_LAMP.defaultBlockState());
				level.setBlockAndUpdate(sun.east(1), copper);
				for (int i = 2; i <= 5; i++) level.setBlockAndUpdate(sun.east(i), iron);
				level.setBlockAndUpdate(sun.east(6), copper);
				level.setBlockAndUpdate(sun.east(2).north(), Blocks.CONCRETE.black().defaultBlockState());

				level.setBlockAndUpdate(strong.east(1), copper);
				for (int i = 2; i <= 4; i++) level.setBlockAndUpdate(strong.east(i), iron);
				level.setBlockAndUpdate(strong.east(5), copper);
				level.setBlockAndUpdate(strong.east(2).below(), Blocks.MAGMA_BLOCK.defaultBlockState());
				level.setBlockAndUpdate(strong.east(4).below(), Blocks.BLUE_ICE.defaultBlockState());

				level.setBlockAndUpdate(lone.east(1), copper);
				level.setBlockAndUpdate(lone.east(2), iron);
				level.setBlockAndUpdate(lone.east(3), iron);
				level.setBlockAndUpdate(lone.east(2).north(), Blocks.CONCRETE.black().defaultBlockState());
			});
			context.waitTicks(SETTLE);

			int noon = signal(server, sun.east(1));
			check(noon == 7, "the sunlit junction read " + noon + " at noon, not 7");
			check(signal(server, sun.east(6)) == 0, "the shaded junction read " + signal(server, sun.east(6)));
			check(lit(server, sun), "a lamp beside the sunlit junction was dark at noon");
			int hard = signal(server, strong.east(1));
			// Magma 10 less the ice's 15 three iron away, 1; the ice's end 4 less 15, -11: 12 apart.
			check(hard == 12, "magma against blue ice read " + hard + ", not 12");
			check(signal(server, lone.east(1)) == 0, "copper on iron with no second junction read " + signal(server, lone.east(1)));

			server.runOnServer(s -> command(s, "time set 1000"));
			context.waitTicks(30);
			int morning = signal(server, sun.east(1));
			check(morning > 0 && morning < noon, "the sunlit junction read " + morning + " in the morning, against " + noon + " at noon");

			server.runOnServer(s -> command(s, "time set midnight"));
			context.waitTicks(30);
			check(signal(server, sun.east(1)) == 0, "the junction read " + signal(server, sun.east(1)) + " at midnight");
			check(!lit(server, sun), "a lamp beside the junction stayed lit at midnight");

			server.runOnServer(s -> {
				command(s, "time set noon");
				command(s, "weather rain");
			});
			context.waitTicks(30);
			check(signal(server, sun.east(1)) == 0, "the junction read " + signal(server, sun.east(1)) + " at noon in the rain");
			server.runOnServer(s -> command(s, "weather clear"));
		}
		context.waitTicks(10);
	}

	private static int signal(TestServerContext server, BlockPos pos) {
		return server.computeOnServer(s -> ConductiveCopper.signalAt(s.overworld(), pos));
	}

	private static boolean lit(TestServerContext server, BlockPos lamp) {
		return server.computeOnServer(s -> s.overworld().getBlockState(lamp).getValue(net.minecraft.world.level.block.RedstoneLampBlock.LIT));
	}

	private static void command(net.minecraft.server.MinecraftServer s, String command) {
		s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withSuppressedOutput(), command);
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
