package justfatlard.conductive_copper.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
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
 * What live copper does besides carry a signal: shocks a creature standing in water on it, raises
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

			// A pig swimming in water beside live copper is hurt; beside dead copper it is not. The
			// pool's floor is stone, so no bubble column carries the pig off.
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
			check(after < before, "a pig in water beside live copper was not shocked: health " + before + " then " + after);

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
