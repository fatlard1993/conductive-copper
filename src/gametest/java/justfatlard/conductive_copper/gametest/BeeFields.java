package justfatlard.conductive_copper.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.bee.Bee;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * Bees in glass tunnels six long, all within reach of copper in the floor at the west end: fed 15,
 * the bees keep away from it, hardly ever coming within two blocks; fed 6, they gather over it.
 * The weak floor is fed down a shaft of fresh copper, which carries the same 6, and three blocks of
 * oxidized copper below the bees' reach, so nothing strongly charged is near them. A lane over dead copper is the measure of bees left to wander. Each lane
 * holds six bees, started alike and sampled for thirty seconds.
 *
 * <p>Full level only.
 */
public final class BeeFields implements FabricClientGameTest {
	private static final int LENGTH = 6, BEES = 6, DEPTH = 12, SAMPLES = 60;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equals(System.getProperty("pandorical.test.level", "smoke"))) return;

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			BlockPos spawn = server.computeOnServer(s -> connection.getServerPlayer().blockPosition());
			BlockPos origin = new BlockPos(spawn.getX() - 20, 200, spawn.getZ() - 20);
			BlockPos strong = origin, weak = origin.south(14), dead = origin.south(28);
			BlockState copper = Blocks.COPPER_BLOCK.waxed().unaffected().defaultBlockState();

			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withSuppressedOutput(), "weather clear");
				for (BlockPos lane : List.of(strong, weak, dead)) {
					for (int x = -1; x <= LENGTH; x++) for (int z = -1; z <= 1; z++) for (int y = -DEPTH; y <= 4; y++) {
						boolean wall = x == -1 || x == LENGTH || z != 0 || y == -1 || y == 4;
						BlockState state = y < -1 ? Blocks.AIR.defaultBlockState()
							: wall ? (y == -1 ? Blocks.STONE : Blocks.GLASS).defaultBlockState() : Blocks.AIR.defaultBlockState();
						level.setBlockAndUpdate(lane.offset(x, y, z), state);
					}
					level.setBlockAndUpdate(lane.below(), copper);
				}
				level.setBlockAndUpdate(strong.below(2), Blocks.REDSTONE_BLOCK.defaultBlockState());
				for (int i = 2; i <= 8; i++) level.setBlockAndUpdate(weak.below(i), copper);
				for (int i = 9; i <= 11; i++) level.setBlockAndUpdate(weak.below(i), Blocks.COPPER_BLOCK.waxed().oxidized().defaultBlockState());
				level.setBlockAndUpdate(weak.below(DEPTH), Blocks.REDSTONE_BLOCK.defaultBlockState());
			});
			context.waitTicks(10);
			int strongSignal = server.computeOnServer(s -> justfatlard.conductive_copper.ConductiveCopper.signalAt(s.overworld(), strong.below()));
			int weakSignal = server.computeOnServer(s -> justfatlard.conductive_copper.ConductiveCopper.signalAt(s.overworld(), weak.below()));
			check(strongSignal == 15 && weakSignal == 6, "the floors read " + strongSignal + " and " + weakSignal + ", not 15 and 6");

			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (BlockPos lane : List.of(strong, weak, dead)) {
					for (int i = 0; i < BEES; i++) {
						Bee bee = net.minecraft.world.entity.EntityTypes.BEE.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
						// Every lane starts its bees the same, spread along the tunnel.
						bee.snapTo(lane.getX() + 0.5 + i % LENGTH, lane.getY() + 1, lane.getZ() + 0.5, 0, 0);
						bee.setPersistenceRequired();
						level.addFreshEntity(bee);
					}
				}
			});
			context.waitTicks(60);

			double[] sum = new double[3];
			int[] close = new int[3];
			int samples = SAMPLES;
			for (int i = 0; i < samples; i++) {
				context.waitTicks(10);
				double[][] now = server.computeOnServer(s -> new double[][] {
					along(s.overworld(), strong), along(s.overworld(), weak), along(s.overworld(), dead)});
				for (int k = 0; k < 3; k++) for (double x : now[k]) {
					sum[k] += x / BEES;
					if (x < 2) close[k]++;
				}
			}
			String all = " (on average strong " + sum[0] / samples + ", weak " + sum[1] / samples + ", dead " + sum[2] / samples
				+ "; within two blocks of the copper " + close[0] + ", " + close[1] + ", " + close[2] + " of " + samples * BEES + ")";
			int total = samples * BEES;
			// Bees left to wander come within two blocks up to about 60 percent of the time, and over weak
			// copper about 80, so the bar sits between.
			check(close[0] <= total / 25, "bees came within two blocks of strongly charged copper " + close[0] + " times" + all);
			check(close[1] >= total * 70 / 100, "bees came within two blocks of weakly charged copper only " + close[1] + " times" + all);
		}
		context.waitTicks(10);
	}

	/** How far along the tunnel each of its bees is, from the copper's end. */
	private static double[] along(ServerLevel level, BlockPos lane) {
		List<Bee> bees = level.getEntitiesOfClass(Bee.class, new AABB(net.minecraft.world.phys.Vec3.atCenterOf(lane.offset(-1, -1, -1)), net.minecraft.world.phys.Vec3.atCenterOf(lane.offset(LENGTH, 4, 1))));
		if (bees.size() != BEES) throw new AssertionError(bees.size() + " bees in a lane, not " + BEES);
		return bees.stream().mapToDouble(bee -> bee.getX() - lane.getX()).toArray();
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
