package justfatlard.conductive_copper.gametest;

import justfatlard.conductive_copper.Heat;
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
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * Copper and iron carrying heat and cold: how warm each block of a line is, snow and ice melting
 * against warm metal, hot metal burning what stands on it, and water quenching it.
 *
 * <p>Full level only. Waxed copper, so the fast random ticks the melting needs do not weather it.
 */
public final class HeatCarries implements FabricClientGameTest {

	private static final int SETTLE = 8;
	private static final Block COPPER = Blocks.COPPER_BLOCK.waxed().unaffected();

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
				for (int x = -2; x <= 14; x++) for (int z = -2; z <= 32; z++) for (int y = -1; y <= 3; y++) {
					level.setBlockAndUpdate(origin.offset(x, y, z), (y == -1 ? Blocks.STONE : Blocks.AIR).defaultBlockState());
				}
			});
			context.waitTicks(SETTLE);

			// Lava at one end of a copper line: each block a degree cooler than the last.
			BlockPos line = origin;
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(line, Blocks.MAGMA_BLOCK.defaultBlockState());
				for (int i = 1; i <= 4; i++) level.setBlockAndUpdate(line.east(i), COPPER.defaultBlockState());
			});
			int first = heat(server, line.east()), fourth = heat(server, line.east(4));
			check(first == 10 && fourth == 7, "copper beside a magma block read " + first + " and three blocks on " + fourth + ", not 10 and 7");

			// Iron carries heat at three a block; gold carries none.
			BlockPos iron = origin.south(2);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(iron, Blocks.MAGMA_BLOCK.defaultBlockState());
				level.setBlockAndUpdate(iron.east(), Blocks.IRON_BLOCK.defaultBlockState());
				level.setBlockAndUpdate(iron.east(2), COPPER.defaultBlockState());
				// Well clear of the iron, so nothing reaches this copper but through the gold.
				level.setBlockAndUpdate(iron.east(8), Blocks.MAGMA_BLOCK.defaultBlockState());
				level.setBlockAndUpdate(iron.east(9), Blocks.GOLD_BLOCK.defaultBlockState());
				level.setBlockAndUpdate(iron.east(10), COPPER.defaultBlockState());
			});
			int pastIron = heat(server, iron.east(2)), pastGold = heat(server, iron.east(10));
			check(pastIron == 7, "copper past a block of iron from magma read " + pastIron + ", not 7");
			check(pastGold == 0, "copper past gold from magma read " + pastGold + ", not 0");

			// Blue ice makes copper cold.
			BlockPos cold = origin.south(5);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(cold, Blocks.BLUE_ICE.defaultBlockState());
				level.setBlockAndUpdate(cold.east(), COPPER.defaultBlockState());
			});
			int chilled = heat(server, cold.east());
			check(chilled == -15, "copper beside blue ice read " + chilled + ", not -15");

			// Snow on warm copper and ice against it melt; packed ice against warm copper does not.
			BlockPos melt = origin.south(7), packed = origin.south(25);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(melt, Blocks.MAGMA_BLOCK.defaultBlockState());
				for (int i = 1; i <= 6; i++) level.setBlockAndUpdate(melt.east(i), COPPER.defaultBlockState());
				level.setBlockAndUpdate(melt.east(5).above(), Blocks.SNOW.defaultBlockState());
				level.setBlockAndUpdate(melt.east(6).south(), Blocks.ICE.defaultBlockState());
				// Packed ice on a line of its own: touching the snow's line, its cold would chill that too.
				// Magma warms this copper to 10 and the ice chills it by 8: warm, not hot.
				level.setBlockAndUpdate(packed, Blocks.MAGMA_BLOCK.defaultBlockState());
				level.setBlockAndUpdate(packed.east(), COPPER.defaultBlockState());
				level.setBlockAndUpdate(packed.east().above(), Blocks.PACKED_ICE.defaultBlockState());
			});
			// One random tick each, called as the level calls it: through the block state, where the
			// melting hooks in. Waiting on real random ticks would make the test slow and a gamble.
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (BlockPos pos : new BlockPos[] {melt.east(5).above(), melt.east(6).south(), packed.east().above()}) {
					level.getBlockState(pos).randomTick(level, pos, level.getRandom());
				}
			});
			boolean packedTicks = server.computeOnServer(s -> Blocks.PACKED_ICE.defaultBlockState().isRandomlyTicking());
			check(packedTicks, "packed ice gets no random ticks, so warm metal could never soften it");
			check(!is(server, melt.east(5).above(), Blocks.SNOW), "snow on warm copper did not melt");
			check(!is(server, melt.east(6).south(), Blocks.ICE), "ice against warm copper did not melt");
			check(heat(server, packed.east()) == 2, "copper between magma and packed ice read " + heat(server, packed.east()) + ", not 2");
			check(is(server, packed.east().above(), Blocks.PACKED_ICE), "packed ice softened against copper only warm, not hot");

			// Hot copper burns a pig standing on it; warm copper does not, and thaws it.
			BlockPos floor = origin.south(10);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(floor, Blocks.MAGMA_BLOCK.defaultBlockState());
				for (int i = 1; i <= 10; i++) level.setBlockAndUpdate(floor.east(i), COPPER.defaultBlockState());
				for (int i = 0; i <= 11; i++) {
					level.setBlockAndUpdate(floor.east(i).north(), Blocks.GLASS.defaultBlockState());
					level.setBlockAndUpdate(floor.east(i).south(), Blocks.GLASS.defaultBlockState());
					level.setBlockAndUpdate(floor.east(i).north().above(), Blocks.GLASS.defaultBlockState());
					level.setBlockAndUpdate(floor.east(i).south().above(), Blocks.GLASS.defaultBlockState());
				}
				level.setBlockAndUpdate(floor.east(2).above(), Blocks.GLASS.defaultBlockState());
				level.setBlockAndUpdate(floor.east(2).above(2), Blocks.GLASS.defaultBlockState());
				level.setBlockAndUpdate(floor.east(4).above(), Blocks.GLASS.defaultBlockState());
				level.setBlockAndUpdate(floor.east(11), Blocks.GLASS.defaultBlockState());
				level.setBlockAndUpdate(floor.east(11).above(), Blocks.GLASS.defaultBlockState());
			});
			// Penned on hot copper (8 to 9) and on warm (3 and less) by glass walls across the line.
			UUID burnt = pig(server, floor.east(1).above());
			UUID warm = pig(server, floor.east(9).above());
			server.runOnServer(s -> ((Pig) s.overworld().getEntity(warm)).setTicksFrozen(100));
			context.waitTicks(40);
			float burntHealth = health(server, burnt), warmHealth = health(server, warm);
			check(burntHealth < 10, "a pig on hot copper was not burnt: health " + burntHealth);
			check(warmHealth == 10, "a pig on copper only warm was hurt: health " + warmHealth);
			int frozen = server.computeOnServer(s -> ((Pig) s.overworld().getEntity(warm)).getTicksFrozen());
			check(frozen == 0, "a pig on warm copper was still frozen: " + frozen);

			// Water poured on hot copper boils off and quenches the block, cutting the heat past it.
			BlockPos quench = origin.south(13);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(quench, Blocks.MAGMA_BLOCK.defaultBlockState());
				for (int i = 1; i <= 3; i++) level.setBlockAndUpdate(quench.east(i), COPPER.defaultBlockState());
			});
			check(heat(server, quench.east(3)) == 8, "the line to quench was not hot to begin with");
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(quench.east(1).above(), Blocks.WATER.defaultBlockState()));
			context.waitTicks(2);
			check(is(server, quench.east(1).above(), Blocks.AIR), "water on hot copper did not boil off");
			int past = heat(server, quench.east(3));
			check(past == 0, "heat still crossed the quenched block: " + past);

			// The same exposed copper lane three times over: plain, chilled by blue ice under its first
			// block, heated by a magma block there. Cold metal loses less, hot metal more.
			BlockPos lanes = origin.south(16);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (int lane = 0; lane < 3; lane++) {
					BlockPos at = lanes.south(lane * 3);
					level.setBlockAndUpdate(at, Blocks.REDSTONE_BLOCK.defaultBlockState());
					for (int i = 1; i <= 5; i++) level.setBlockAndUpdate(at.east(i), Blocks.COPPER_BLOCK.waxed().exposed().defaultBlockState());
				}
				level.setBlockAndUpdate(lanes.south(3).east().below(), Blocks.BLUE_ICE.defaultBlockState());
				level.setBlockAndUpdate(lanes.south(6).east().below(), Blocks.MAGMA_BLOCK.defaultBlockState());
			});
			context.waitTicks(SETTLE);
			int plain = signal(server, lanes.east(5)), cooled = signal(server, lanes.south(3).east(5)), heated = signal(server, lanes.south(6).east(5));
			check(cooled > plain && plain > heated,
				"exposed copper read " + cooled + " chilled, " + plain + " plain and " + heated + " heated, not falling in that order");

			// Heat reaching a line only through an iron block, which carries no signal and so passes
			// on no neighbour update: the lamp must still hear of it. Four oxidized copper bring 3 to
			// the lamp; hot, they lose four a block and bring nothing.
			BlockPos run = origin.south(29).above();
			BlockPos bridge = run.east().below(), lava = bridge.north();
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(run, Blocks.REDSTONE_BLOCK.defaultBlockState());
				for (int i = 1; i <= 4; i++) level.setBlockAndUpdate(run.east(i), Blocks.COPPER_BLOCK.waxed().oxidized().defaultBlockState());
				level.setBlockAndUpdate(run.east(5), Blocks.REDSTONE_LAMP.defaultBlockState());
				level.setBlockAndUpdate(bridge, Blocks.IRON_BLOCK.defaultBlockState());
				for (BlockPos wall : new BlockPos[] {lava.north(), lava.west(), lava.east(), lava.above()}) {
					level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
				}
			});
			context.waitTicks(SETTLE);
			check(lit(server, run.east(5)), "the lamp past four oxidized copper was not lit to begin with");
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(lava, Blocks.LAVA.defaultBlockState()));
			context.waitTicks(SETTLE);
			check(!lit(server, run.east(5)), "lava heating the line through an iron block left the lamp lit");
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(lava, Blocks.STONE.defaultBlockState()));
			context.waitTicks(SETTLE);
			check(lit(server, run.east(5)), "the lamp stayed dark after the lava was gone");
		}
		context.waitTicks(10);
	}

	private static boolean lit(TestServerContext server, BlockPos lamp) {
		return server.computeOnServer(s -> s.overworld().getBlockState(lamp).getValue(net.minecraft.world.level.block.RedstoneLampBlock.LIT));
	}

	private static int signal(TestServerContext server, BlockPos pos) {
		return server.computeOnServer(s -> justfatlard.conductive_copper.ConductiveCopper.signalAt(s.overworld(), pos));
	}

	private static int heat(TestServerContext server, BlockPos pos) {
		return server.computeOnServer(s -> Heat.at(s.overworld(), pos));
	}

	private static UUID pig(TestServerContext server, BlockPos at) {
		return server.computeOnServer(s -> {
			ServerLevel level = s.overworld();
			Pig animal = EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND);
			animal.snapTo(Vec3.atBottomCenterOf(at));
			level.addFreshEntity(animal);
			return animal.getUUID();
		});
	}

	private static float health(TestServerContext server, UUID id) {
		return server.computeOnServer(s -> ((Pig) s.overworld().getEntity(id)).getHealth());
	}

	private static boolean is(TestServerContext server, BlockPos pos, Block block) {
		return server.computeOnServer(s -> s.overworld().getBlockState(pos).is(block));
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
