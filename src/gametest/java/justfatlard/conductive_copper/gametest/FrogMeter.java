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
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.frog.Frog;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * A frog penned on live copper hops, unhurt; one penned on dead copper sits still; and a frog
 * standing wet on copper a coil kicks to sixteen is not shocked, where a pig beside it is, and
 * neither is shocked by redstone's fifteen.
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

			// Wet: each standing in a waterlogged copper slab on the ring of one coil. Fed steady,
			// the coil carries fifteen and shocks nobody; cut, it kicks sixteen through the metal,
			// and the pig is shocked where the frog is not. Plain water over live copper would bubble
			// and lift them off the metal.
			BlockState puddle = Blocks.CUT_COPPER_SLAB.waxed().unaffected().defaultBlockState()
				.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED, true);
			BlockPos core = origin.south(12).east(1), feed = core.north(2);
			BlockPos frogPond = core.west().above(), pigPond = core.east().above();
			int[] wet = server.computeOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(core, Blocks.IRON_BLOCK.defaultBlockState());
				for (Direction dir : Direction.Plane.HORIZONTAL) level.setBlockAndUpdate(core.relative(dir), copper);
				level.setBlockAndUpdate(feed, Blocks.REDSTONE_BLOCK.defaultBlockState());
				int[] ids = new int[2];
				BlockPos[] pens = {frogPond, pigPond};
				for (int i = 0; i < 2; i++) {
					BlockPos pen = pens[i];
					level.setBlockAndUpdate(pen, puddle);
					// Walled from the slab up, since a pig on a slab steps down off it.
					for (Direction dir : Direction.Plane.HORIZONTAL) {
						for (int y = 0; y <= 2; y++) level.setBlockAndUpdate(pen.relative(dir).above(y), Blocks.GLASS.defaultBlockState());
					}
					level.setBlockAndUpdate(pen.above(3), Blocks.GLASS.defaultBlockState());
					// The wall the two pens share is stone: glass between two copper slabs is a
					// capacitor, which would hold the coil's feed up after the cut and stop its kick.
					level.setBlockAndUpdate(core.above(), Blocks.STONE.defaultBlockState());
					net.minecraft.world.entity.Mob mob = i == 0
						? EntityTypes.FROG.create(level, EntitySpawnReason.COMMAND)
						: EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND);
					mob.snapTo(Vec3.atCenterOf(pen));
					level.addFreshEntity(mob);
					ids[i] = mob.getId();
				}
				return ids;
			});
			context.waitTicks(100);
			int steady = server.computeOnServer(s -> ConductiveCopper.signalAt(s.overworld(), pigPond));
			check(steady == ConductiveCopper.REDSTONE_MAX, "the coil under the pens carried " + steady + " fed steady, not " + ConductiveCopper.REDSTONE_MAX);
			check(lost(server, wet[1]) == 0, "a wet pig on copper carrying redstone's fifteen was shocked: lost " + lost(server, wet[1]));
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(feed, Blocks.STONE.defaultBlockState()));
			// What the pig stood in, tick by tick, so a failure says which link broke.
			StringBuilder seen = new StringBuilder();
			for (int t = 0; t < 20; t++) {
				context.waitTick();
				String now = server.computeOnServer(s -> {
					ServerLevel level = s.overworld();
					net.minecraft.world.entity.LivingEntity pig = (net.minecraft.world.entity.LivingEntity) level.getEntity(wet[1]);
					return " [" + ConductiveCopper.signalAt(level, pigPond) + (justfatlard.conductive_copper.Overdrive.active(level) ? " live" : "")
						+ (pig.onGround() ? "" : " aloft") + (pig.isInWaterOrRain() ? "" : " dry") + (pig.getOnPos().equals(pigPond) ? "" : " off " + pig.getOnPos()) + "]";
				});
				seen.append(now);
			}
			check(lost(server, wet[1]) > 0, "a wet pig on copper a coil kicked to sixteen was not shocked, so the wet frog proves nothing; slab, tick by tick:" + seen);
			check(lost(server, wet[0]) == 0, "a wet frog on copper a coil kicked to sixteen was shocked: lost " + lost(server, wet[0]));
		}
		context.waitTicks(10);
	}

	private static float lost(TestServerContext server, int id) {
		return server.computeOnServer(s -> {
			net.minecraft.world.entity.LivingEntity mob = (net.minecraft.world.entity.LivingEntity) s.overworld().getEntity(id);
			return mob.getMaxHealth() - mob.getHealth();
		});
	}

	private static double y(TestServerContext server, int id) {
		return server.computeOnServer(s -> s.overworld().getEntity(id).getY());
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
