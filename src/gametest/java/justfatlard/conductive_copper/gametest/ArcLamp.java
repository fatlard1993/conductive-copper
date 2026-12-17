package justfatlard.conductive_copper.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The carbon arc lamp: a fed capacitor with a block of coal on each plate's line, facing across one
 * block of air, flashes over and over; the same coal on two plain lines, no capacitor between them,
 * never does.
 *
 * <p>Full level only.
 */
public final class ArcLamp implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equals(System.getProperty("pandorical.test.level", "smoke"))) return;

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			BlockPos spawn = server.computeOnServer(s -> connection.getServerPlayer().blockPosition());
			BlockPos origin = new BlockPos(spawn.getX() - 8, 200, spawn.getZ() - 8);
			BlockState copper = Blocks.COPPER_BLOCK.waxed().unaffected().defaultBlockState();
			BlockPos lamp = origin.south(1), plain = origin.south(6);

			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (int x = -2; x <= 6; x++) for (int z = -2; z <= 9; z++) for (int y = -1; y <= 2; y++) {
					level.setBlockAndUpdate(origin.offset(x, y, z), (y == -1 ? Blocks.STONE : Blocks.AIR).defaultBlockState());
				}
				for (BlockPos lane : new BlockPos[] {lamp, plain}) {
					level.setBlockAndUpdate(lane.east(1), copper);
					level.setBlockAndUpdate(lane.east(3), copper);
					level.setBlockAndUpdate(lane.east(1).north(), Blocks.COAL_BLOCK.defaultBlockState());
					level.setBlockAndUpdate(lane.east(3).north(), Blocks.COAL_BLOCK.defaultBlockState());
					level.setBlockAndUpdate(lane, Blocks.REDSTONE_BLOCK.defaultBlockState());
				}
				level.setBlockAndUpdate(lamp.east(2), Blocks.WOOL.white().defaultBlockState());
			});

			BlockPos gap = lamp.east(2).north(), plainGap = plain.east(2).north();
			int flashes = 0, plainFlashes = 0, brightest = 0;
			boolean was = false;
			for (int t = 0; t < 160; t++) {
				context.waitTicks(1);
				boolean now = server.computeOnServer(s -> s.overworld().getBlockState(gap).is(Blocks.LIGHT));
				if (now && !was) flashes++;
				was = now;
				if (now) brightest = Math.max(brightest, server.computeOnServer(s -> s.overworld().getBrightness(LightLayer.BLOCK, gap)));
				if (server.computeOnServer(s -> s.overworld().getBlockState(plainGap).is(Blocks.LIGHT))) plainFlashes++;
			}
			check(flashes >= 2, "a fed capacitor with coal across a gap flashed " + flashes + " times in eight seconds, not 2 or more");
			check(brightest == 15, "an arc lamp's flash lit its gap to " + brightest + ", not 15");
			check(plainFlashes == 0, "coal across a gap on two plain lines flashed");
			boolean dark = server.computeOnServer(s -> {
				ServerLevel level = s.overworld();
				return !level.getBlockState(gap).is(Blocks.LIGHT) || justfatlard.conductive_copper.ArcLamps.flashing(level, gap);
			});
			check(dark, "an arc lamp left a light behind that nothing will clear");
		}
		context.waitTicks(10);
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
