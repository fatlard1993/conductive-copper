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
import net.minecraft.world.entity.animal.frog.Frog;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * A frog penned on live copper hops, unhurt; one penned on dead copper sits still; and a frog
 * standing in water on live copper is not shocked, where a pig in the same pen is.
 *
 * <p>Full level only.
 */
public final class FrogMeter implements FabricClientGameTest {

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
			BlockPos live = origin, dead = origin.south(5);

			int[] frogs = server.computeOnServer(s -> {
				ServerLevel level = s.overworld();
				for (int x = -2; x <= 4; x++) for (int z = -2; z <= 16; z++) for (int y = -1; y <= 4; y++) {
					level.setBlockAndUpdate(origin.offset(x, y, z), (y == -1 ? Blocks.STONE : Blocks.AIR).defaultBlockState());
				}
				int[] ids = new int[2];
				BlockPos[] pens = {live, dead};
				for (int i = 0; i < 2; i++) {
					BlockPos pen = pens[i];
					level.setBlockAndUpdate(pen, copper);
					for (Direction dir : Direction.Plane.HORIZONTAL) {
						for (int y = 1; y <= 3; y++) level.setBlockAndUpdate(pen.relative(dir).above(y), Blocks.GLASS.defaultBlockState());
					}
					level.setBlockAndUpdate(pen.above(4), Blocks.GLASS.defaultBlockState());
					Frog frog = EntityTypes.FROG.create(level, EntitySpawnReason.COMMAND);
					frog.snapTo(Vec3.atBottomCenterOf(pen.above()));
					level.addFreshEntity(frog);
					ids[i] = frog.getId();
				}
				level.setBlockAndUpdate(live.west(), Blocks.REDSTONE_BLOCK.defaultBlockState());
				return ids;
			});
			context.waitTicks(10);

			double floor = live.getY() + 1;
			double liveTop = 0, deadTop = 0;
			for (int t = 0; t < 60; t++) {
				context.waitTicks(1);
				liveTop = Math.max(liveTop, y(server, frogs[0]) - floor);
				deadTop = Math.max(deadTop, y(server, frogs[1]) - floor);
			}
			check(liveTop > 0.2, "a frog on live copper never hopped: highest " + liveTop);
			check(deadTop < 0.1, "a frog on dead copper hopped " + deadTop);
			float health = server.computeOnServer(s -> ((Frog) s.overworld().getEntity(frogs[0])).getHealth());
			float max = server.computeOnServer(s -> ((Frog) s.overworld().getEntity(frogs[0])).getMaxHealth());
			check(health == max, "a frog on live copper was hurt: " + health + " of " + max);

			// Wet: each standing in water over live copper. The pig is shocked; the frog is not.
			BlockPos frogPond = origin.south(10), pigPond = origin.south(14);
			int[] wet = server.computeOnServer(s -> {
				ServerLevel level = s.overworld();
				int[] ids = new int[2];
				BlockPos[] pens = {frogPond, pigPond};
				for (int i = 0; i < 2; i++) {
					BlockPos pen = pens[i];
					level.setBlockAndUpdate(pen, copper);
					level.setBlockAndUpdate(pen.west(), Blocks.REDSTONE_BLOCK.defaultBlockState());
					for (Direction dir : Direction.Plane.HORIZONTAL) {
						for (int y = 1; y <= 3; y++) level.setBlockAndUpdate(pen.relative(dir).above(y), Blocks.GLASS.defaultBlockState());
					}
					level.setBlockAndUpdate(pen.above(4), Blocks.GLASS.defaultBlockState());
					level.setBlockAndUpdate(pen.above(), Blocks.WATER.defaultBlockState());
					net.minecraft.world.entity.Mob mob = i == 0
						? EntityTypes.FROG.create(level, EntitySpawnReason.COMMAND)
						: EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND);
					mob.snapTo(Vec3.atBottomCenterOf(pen.above()));
					level.addFreshEntity(mob);
					ids[i] = mob.getId();
				}
				return ids;
			});
			context.waitTicks(60);
			float[] after = server.computeOnServer(s -> {
				net.minecraft.world.entity.LivingEntity frog = (net.minecraft.world.entity.LivingEntity) s.overworld().getEntity(wet[0]);
				net.minecraft.world.entity.LivingEntity pig = (net.minecraft.world.entity.LivingEntity) s.overworld().getEntity(wet[1]);
				return new float[] {frog.getMaxHealth() - frog.getHealth(), pig.getMaxHealth() - pig.getHealth()};
			});
			check(after[1] > 0, "a pig standing in water on live copper was not shocked, so the wet frog proves nothing");
			check(after[0] == 0, "a frog standing in water on live copper was shocked: lost " + after[0]);
		}
		context.waitTicks(10);
	}

	private static double y(TestServerContext server, int id) {
		return server.computeOnServer(s -> s.overworld().getEntity(id).getY());
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
