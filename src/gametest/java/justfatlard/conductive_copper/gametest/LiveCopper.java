package justfatlard.conductive_copper.gametest;

import justfatlard.conductive_copper.Pulses;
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
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * What live copper does besides carry a signal: leaves a swimmer in water it powers unharmed
 * unless a coil spikes it to high voltage, raises
 * a bubble column out of the water over it, and carries a pulse put into it from outside, such as
 * a static spark.
 *
 * <p>Full level only, built in the sky over the spawn.
 */
public final class LiveCopper implements FabricClientGameTest {

	private static final int SETTLE = 8;
	private static final Block COPPER = Blocks.COPPER_BLOCK.weathering().unaffected();

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equals(System.getProperty("pandorical.test.level", "smoke"))) return;

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			BlockPos spawn = server.computeOnServer(s -> connection.getServerPlayer().blockPosition());
			BlockPos origin = new BlockPos(spawn.getX() - 12, 200, spawn.getZ() - 12);

			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (int x = -2; x <= 12; x++) for (int z = -2; z <= 12; z++) for (int y = -1; y <= 6; y++) {
					level.setBlockAndUpdate(origin.offset(x, y, z), (y == -1 ? Blocks.STONE : Blocks.AIR).defaultBlockState());
				}
			});
			context.waitTicks(SETTLE);

			// A pig swimming in water beside live copper is not hurt: only metal at sixteen shocks,
			// and water never holds it. The pool's floor is stone, so no bubble column
			// carries the pig off.
			BlockPos pool = origin;
			BlockPos rim = pool.east();
			UUID pig = server.computeOnServer(s -> {
				ServerLevel level = s.overworld();
				// Two high, so the pig cannot climb out of the water over it.
				for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) for (int dy = 0; dy <= 1; dy++) {
					if (dx != 0 || dz != 0) level.setBlockAndUpdate(pool.offset(dx, dy, dz), Blocks.GLASS.defaultBlockState());
				}
				level.setBlockAndUpdate(rim, COPPER.defaultBlockState());
				level.setBlockAndUpdate(pool, Blocks.WATER.defaultBlockState());
				Pig animal = EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND);
				animal.snapTo(Vec3.atBottomCenterOf(pool));
				level.addFreshEntity(animal);
				return animal.getUUID();
			});
			context.waitTicks(30);
			float full = server.computeOnServer(s -> ((Pig) s.overworld().getEntity(pig)).getMaxHealth());
			float before = server.computeOnServer(s -> ((Pig) s.overworld().getEntity(pig)).getHealth());
			check(before == full, "a pig in water beside dead copper was hurt");
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(rim.east(), Blocks.REDSTONE_BLOCK.defaultBlockState()));
			context.waitTicks(40);
			boolean swimming = server.computeOnServer(s -> {
				Pig animal = (Pig) s.overworld().getEntity(pig);
				return animal.isInWater() && animal.blockPosition().equals(pool);
			});
			check(swimming, "the pig left the pool, so the shock test proves nothing");
			float after = server.computeOnServer(s -> ((Pig) s.overworld().getEntity(pig)).getHealth());
			check(after == before, "a pig in water beside live copper was shocked: health " + before + " then " + after);

			// A moat: water beside a coil of five turns. Fed steady it is harmless; cut, the coil kicks
			// 20, the water carries 16 or more, and the pig swimming in it is shocked.
			BlockPos core = origin.east(9).south(1), moat = core.east(2), energiser = core.west(2);
			UUID swimmer = server.computeOnServer(s -> {
				ServerLevel level = s.overworld();
				for (int y = 0; y < 5; y++) {
					level.setBlockAndUpdate(core.above(y), Blocks.IRON_BLOCK.defaultBlockState());
					for (Direction dir : Direction.Plane.HORIZONTAL) level.setBlockAndUpdate(core.above(y).relative(dir), COPPER.defaultBlockState());
				}
				for (Direction dir : new Direction[] {Direction.NORTH, Direction.SOUTH, Direction.EAST}) {
					for (int y = 0; y <= 2; y++) level.setBlockAndUpdate(moat.relative(dir).above(y), Blocks.GLASS.defaultBlockState());
				}
				level.setBlockAndUpdate(moat.above(2), Blocks.GLASS.defaultBlockState());
				level.setBlockAndUpdate(moat, Blocks.WATER.defaultBlockState());
				level.setBlockAndUpdate(energiser, Blocks.REDSTONE_BLOCK.defaultBlockState());
				Pig animal = EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND);
				animal.snapTo(Vec3.atBottomCenterOf(moat));
				level.addFreshEntity(animal);
				return animal.getUUID();
			});
			context.waitTicks(60);
			float moatBefore = server.computeOnServer(s -> ((Pig) s.overworld().getEntity(swimmer)).getHealth());
			check(moatBefore == full, "a pig in water beside a steadily fed coil was shocked: health " + moatBefore);
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(energiser, Blocks.STONE.defaultBlockState()));
			context.waitTicks(20);
			boolean stayed = server.computeOnServer(s -> s.overworld().getEntity(swimmer).blockPosition().equals(moat));
			check(stayed, "the pig left the moat, so the high voltage test proves nothing");
			float moatAfter = server.computeOnServer(s -> ((Pig) s.overworld().getEntity(swimmer)).getHealth());
			check(moatAfter < moatBefore, "a pig in water beside a coil kicking 20 was not shocked: health " + moatAfter);

			// Water over live copper bubbles up; cut the power and it is still water again.
			BlockPos well = origin.south(5);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(well, COPPER.defaultBlockState());
				for (int y = 1; y <= 3; y++) {
					for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
						if (dx != 0 || dz != 0) level.setBlockAndUpdate(well.offset(dx, y, dz), Blocks.GLASS.defaultBlockState());
					}
					level.setBlockAndUpdate(well.above(y), Blocks.WATER.defaultBlockState());
				}
			});
			context.waitTicks(SETTLE);
			check(is(server, well.above(), Blocks.WATER), "water over dead copper bubbled");
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(well.below(), Blocks.REDSTONE_BLOCK.defaultBlockState()));
			context.waitTicks(SETTLE);
			check(is(server, well.above(), Blocks.BUBBLE_COLUMN) && is(server, well.above(3), Blocks.BUBBLE_COLUMN),
				"water over live copper did not become a bubble column all the way up");
			check(!server.computeOnServer(s -> s.overworld().getBlockState(well.above()).getValue(BlockStateProperties.DRAG)),
				"the column over live copper pulls down rather than pushing up");
			// It is a lift: a pig riding it, held in by glass over the top, comes to no harm.
			UUID rider = server.computeOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(well.above(4), Blocks.GLASS.defaultBlockState());
				Pig animal = EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND);
				animal.snapTo(Vec3.atBottomCenterOf(well.above()));
				level.addFreshEntity(animal);
				return animal.getUUID();
			});
			context.waitTicks(40);
			boolean riding = server.computeOnServer(s -> s.overworld().getBlockState(s.overworld().getEntity(rider).blockPosition()).is(Blocks.BUBBLE_COLUMN));
			check(riding, "the pig is not in the bubble column, so the ride test proves nothing");
			float ridden = server.computeOnServer(s -> ((Pig) s.overworld().getEntity(rider)).getHealth());
			check(ridden == full, "a pig riding a bubble column over live copper was shocked: health " + ridden);
			server.runOnServer(s -> {
				s.overworld().getEntity(rider).discard();
				s.overworld().setBlockAndUpdate(well.above(4), Blocks.AIR.defaultBlockState());
			});
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(well.below(), Blocks.STONE.defaultBlockState()));
			context.waitTicks(SETTLE);
			check(is(server, well.above(), Blocks.WATER) && is(server, well.above(3), Blocks.WATER),
				"the bubble column stayed after the copper under it went dead");

			// A pulse put into copper lights the lamp at the end of the line, then lets it go out.
			BlockPos spark = origin.south(10);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (int i = 0; i < 3; i++) level.setBlockAndUpdate(spark.east(i), COPPER.defaultBlockState());
				level.setBlockAndUpdate(spark.east(3), Blocks.REDSTONE_LAMP.defaultBlockState());
			});
			context.waitTicks(SETTLE);
			server.runOnServer(s -> Pulses.fire(s.overworld(), spark, 9));
			context.waitTick();
			check(lit(server, spark.east(3)), "a pulse put into copper did not light the lamp at the end of the line");
			context.waitTicks(SETTLE * 2);
			check(!lit(server, spark.east(3)), "the lamp stayed lit after the pulse ended");

		}
		context.waitTicks(10);
	}

	private static boolean is(TestServerContext server, BlockPos pos, Block block) {
		return server.computeOnServer(s -> s.overworld().getBlockState(pos).is(block));
	}

	private static boolean lit(TestServerContext server, BlockPos pos) {
		return server.computeOnServer(s -> s.overworld().getBlockState(pos).getValue(BlockStateProperties.LIT));
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
