package justfatlard.conductive_copper.gametest;

import justfatlard.conductive_copper.ConductiveCopper;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What a coil does that a capacitor cannot.
 *
 * <ul>
 * <li>Kick: a coil fed 9, its feed cut, gives its far line full strength a moment.
 * </ul>
 *
 * <p>Full level only.
 */
public final class CoilRoles implements FabricClientGameTest {
	private static final BlockState COPPER = Blocks.COPPER_BLOCK.waxed().unaffected().defaultBlockState();
	private static final BlockState OXIDIZED = Blocks.COPPER_BLOCK.waxed().oxidized().defaultBlockState();
	private static final BlockState IRON = Blocks.IRON_BLOCK.defaultBlockState();

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equals(System.getProperty("pandorical.test.level", "smoke"))) return;

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			BlockPos spawn = server.computeOnServer(s -> connection.getServerPlayer().blockPosition());
			BlockPos origin = new BlockPos(spawn.getX() - 10, 200, spawn.getZ() - 10);
			BlockPos kick = origin;

			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (int x = -1; x <= 10; x++) for (int z = -2; z <= 23; z++) for (int y = -4; y <= 5; y++) {
					level.setBlockAndUpdate(origin.offset(x, y, z), (y == -1 || y == -4 ? Blocks.STONE : Blocks.AIR).defaultBlockState());
				}
				// Kick: redstone block, two oxidized copper, the ring around x 4, copper past it.
				level.setBlockAndUpdate(kick.east(1), OXIDIZED);
				level.setBlockAndUpdate(kick.east(2), OXIDIZED);
				coil(level, kick.east(4));
				level.setBlockAndUpdate(kick.east(6), COPPER);

			});
			context.waitTicks(10);

			// Kick.
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(kick, Blocks.REDSTONE_BLOCK.defaultBlockState()));
			context.waitTicks(100);
			int steady = signal(server, kick.east(6));
			check(steady == 9, "a coil fed 9 gave its far line " + steady);
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(kick, Blocks.STONE.defaultBlockState()));
			int spike = peak(context, server, kick.east(6), 10);
			check(spike == 15, "a coil whose feed was cut kicked its line only to " + spike);

		}
		context.waitTicks(10);
	}

	/** An iron block with copper on its four sides. */
	private static void coil(ServerLevel level, BlockPos core) {
		level.setBlockAndUpdate(core, IRON);
		for (Direction dir : Direction.Plane.HORIZONTAL) level.setBlockAndUpdate(core.relative(dir), COPPER);
	}

	/** The highest signal read here, tick by tick, over this many ticks. */
	private static int peak(ClientGameTestContext context, TestServerContext server, BlockPos pos, int ticks) {
		int peak = 0;
		for (int i = 0; i < ticks; i++) {
			context.waitTicks(1);
			peak = Math.max(peak, signal(server, pos));
		}
		return peak;
	}

	private static int signal(TestServerContext server, BlockPos pos) {
		return server.computeOnServer(s -> ConductiveCopper.signalAt(s.overworld(), pos));
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
