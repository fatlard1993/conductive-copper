package justfatlard.conductive_copper.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;

/**
 * Server tick time with copper at work, printed as BENCH lines, asserting nothing: sixteen lines of
 * copper switched on and off, a transformer energiser pulsing a line into a pool of fish, and the
 * pool alone. It builds with vanilla blocks only, so the same file runs against an older jar.
 *
 * <p>Bench level only: {@code -Ptest.level=bench}.
 */
public final class Bench implements FabricClientGameTest {

	private static final int LINES = 16, LENGTH = 64, POOL = 24, FISH = 150, PHASE = 200;
	private static final BlockState COPPER = Blocks.COPPER_BLOCK.waxed().unaffected().defaultBlockState();
	private static final BlockState REDSTONE = Blocks.REDSTONE_BLOCK.defaultBlockState();
	private static final BlockState STONE = Blocks.STONE.defaultBlockState();

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"bench".equals(System.getProperty("pandorical.test.level", "smoke"))) return;

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			BlockPos spawn = server.computeOnServer(s -> connection.getServerPlayer().blockPosition());
			BlockPos origin = new BlockPos(spawn.getX() - 40, 200, spawn.getZ() - 40);
			BlockPos core = origin.offset(LENGTH + 6, 0, 4), pool = core.offset(4, 0, -POOL / 2);

			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (int i = 0; i < LINES; i++) {
					BlockPos line = origin.south(i * 2);
					for (int x = 0; x < LENGTH; x++) level.setBlockAndUpdate(line.east(x), COPPER);
					level.setBlockAndUpdate(line.east(LENGTH), Blocks.REDSTONE_LAMP.defaultBlockState());
				}
				// A transformer: one turn below, bare iron, two turns above, the top line running to the pool.
				ring(level, core);
				level.setBlockAndUpdate(core.above(), Blocks.IRON_BLOCK.defaultBlockState());
				ring(level, core.above(2));
				ring(level, core.above(3));
				level.setBlockAndUpdate(core.west(2), COPPER);
				for (int x = 2; x < 4; x++) level.setBlockAndUpdate(core.above(2).east(x), COPPER);
				for (int x = -1; x <= POOL; x++) for (int z = -1; z <= POOL; z++) for (int y = -1; y <= 3; y++) {
					boolean wall = x < 0 || z < 0 || x == POOL || z == POOL || y < 0;
					BlockPos at = pool.offset(x, y, z);
					if (wall) level.setBlockAndUpdate(at, Blocks.GLASS.defaultBlockState());
					else level.setBlockAndUpdate(at, y < 3 ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState());
				}
				// The energiser's line dips into the pool's corner.
				level.setBlockAndUpdate(pool.offset(0, 2, POOL / 2).west(), COPPER);
				for (int i = 0; i < FISH; i++) {
					Mob fish = EntityTypes.COD.create(level, EntitySpawnReason.COMMAND);
					fish.snapTo(Vec3.atCenterOf(pool.offset(i % POOL, 1, (i * 7) % POOL)));
					level.addFreshEntity(fish);
				}
			});
			context.waitTicks(100);

			phase(context, server, origin, core, "idle", false, false);
			phase(context, server, origin, core, "lines", true, false);
			phase(context, server, origin, core, "lines+energiser", true, true);
			phase(context, server, origin, core, "lines", true, false);
			phase(context, server, origin, core, "lines+energiser", true, true);
			phase(context, server, origin, core, "energiser", false, true);
		}
		context.waitTicks(10);
	}

	/** One phase: the lines switched every two ticks, the energiser every ten, then the last hundred ticks' times. */
	private static void phase(ClientGameTestContext context, TestServerContext server, BlockPos origin, BlockPos core,
			String name, boolean lines, boolean energiser) {
		for (int t = 0; t < PHASE; t++) {
			int tick = t;
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				if (lines && tick % 2 == 0) {
					BlockState feed = (tick / 2) % 2 == 0 ? REDSTONE : STONE;
					for (int i = 0; i < LINES; i++) level.setBlockAndUpdate(origin.south(i * 2).west(), feed);
				}
				if (energiser && tick % 10 == 0) level.setBlockAndUpdate(core.west(3), (tick / 10) % 2 == 0 ? REDSTONE : STONE);
			});
			context.waitTick();
		}
		long[] times = server.computeOnServer(s -> s.getTickTimesNanos().clone());
		long[] sorted = times.clone();
		Arrays.sort(sorted);
		double mean = Arrays.stream(times).average().orElse(0) / 1e6;
		System.out.printf("BENCH %-16s mean %.2f ms  p50 %.2f ms  p95 %.2f ms  max %.2f ms%n", name, mean,
			sorted[sorted.length / 2] / 1e6, sorted[sorted.length * 95 / 100] / 1e6, sorted[sorted.length - 1] / 1e6);
		server.runOnServer(s -> s.overworld().setBlockAndUpdate(core.west(3), STONE));
		for (int i = 0; i < LINES; i++) {
			BlockPos feed = origin.south(i * 2).west();
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(feed, STONE));
		}
		context.waitTicks(20);
	}

	private static void ring(ServerLevel level, BlockPos core) {
		level.setBlockAndUpdate(core, Blocks.IRON_BLOCK.defaultBlockState());
		for (Direction dir : Direction.Plane.HORIZONTAL) level.setBlockAndUpdate(core.relative(dir), COPPER);
	}
}
