package justfatlard.conductive_copper.gametest;

import justfatlard.conductive_copper.ConductiveCopper;
import justfatlard.conductive_copper.Heat;
import justfatlard.conductive_copper.Shocks;
import justfatlard.conductive_copper.Surges;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Materials besides metal and water: what a wet or dry sponge, mud, clay, terracotta and a block of
 * coal cost a signal; coal catching beside hot copper; mud grounding a surge; carpet soaked by rain
 * or water, and wool blocks too; a dark block warming copper in the sun, and a line it warms
 * changing when the sun goes down.
 *
 * <p>Full level only.
 */
public final class Materials implements FabricClientGameTest {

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
			BlockState copper = Blocks.COPPER_BLOCK.waxed().unaffected().defaultBlockState();

			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (int x = -2; x <= 12; x++) for (int z = -2; z <= 36; z++) for (int y = -1; y <= 3; y++) {
					level.setBlockAndUpdate(origin.offset(x, y, z), (y == -1 ? Blocks.STONE : Blocks.AIR).defaultBlockState());
				}
				command(s, "weather clear");
				command(s, "time set noon");
			});
			context.waitTicks(SETTLE);

			// A redstone block, the material, then copper: the copper reads 15 less the material.
			Block[] materials = {Blocks.WET_SPONGE, Blocks.SPONGE, Blocks.MUD, Blocks.CLAY, Blocks.TERRACOTTA, Blocks.COAL_BLOCK};
			int[] expected = {11, 0, 10, 9, 0, 13};
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (int i = 0; i < materials.length; i++) {
					BlockPos lane = origin.south(i * 2);
					level.setBlockAndUpdate(lane.east(1), materials[i].defaultBlockState());
					level.setBlockAndUpdate(lane.east(2), copper);
					level.setBlockAndUpdate(lane, Blocks.REDSTONE_BLOCK.defaultBlockState());
				}
			});
			context.waitTicks(SETTLE);
			for (int i = 0; i < materials.length; i++) {
				BlockPos at = origin.south(i * 2).east(2);
				int read = server.computeOnServer(s -> ConductiveCopper.signalAt(s.overworld(), at));
				check(read == expected[i], "copper past " + materials[i] + " read " + read + ", not " + expected[i]);
			}

			// Coal beside hot copper catches.
			BlockPos coal = origin.south(14);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(coal, Blocks.MAGMA_BLOCK.defaultBlockState());
				level.setBlockAndUpdate(coal.east(), copper);
				level.setBlockAndUpdate(coal.east(2), Blocks.COAL_BLOCK.defaultBlockState());
			});
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.getBlockState(coal.east(2)).randomTick(level, coal.east(2), level.getRandom());
			});
			boolean burning = server.computeOnServer(s -> s.overworld().getBlockState(coal.east(2).above()).is(Blocks.FIRE));
			check(burning, "a block of coal beside hot copper did not catch");

			// Mud in a line grounds lightning: the chain in it survives.
			BlockPos mud = origin.south(17);
			Surges.Outcome outcome = server.computeOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(mud.east(1), copper);
				level.setBlockAndUpdate(mud.east(2), Blocks.IRON_CHAIN.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
				level.setBlockAndUpdate(mud.east(3), copper);
				level.setBlockAndUpdate(mud.east(4), Blocks.MUD.defaultBlockState());
				level.setBlockAndUpdate(mud.east(1).above(), Blocks.LIGHTNING_ROD.waxed().unaffected().defaultBlockState());
				return Surges.strike(level, mud.east(1).above());
			});
			check(outcome == Surges.Outcome.GROUNDED, "lightning on a line ending in mud " + outcome + " instead of going to ground");

			// Lightning with nowhere to go arcs, and leaves high voltage on the metal by the rod.
			BlockPos bare = mud.east(7);
			int[] struck = server.computeOnServer(s -> {
				ServerLevel level = s.overworld();
				for (int i = 0; i < 4; i++) level.setBlockAndUpdate(bare.east(i), copper);
				level.setBlockAndUpdate(bare.above(), Blocks.LIGHTNING_ROD.waxed().unaffected().defaultBlockState());
				// A lamp the line powers, and planks beside the copper powering it: redstone takes 15, the rest is heat.
				level.setBlockAndUpdate(bare.east(2).south(), Blocks.REDSTONE_LAMP.defaultBlockState());
				level.setBlockAndUpdate(bare.east(2).north(), Blocks.OAK_PLANKS.defaultBlockState());
				Surges.Outcome arced = Surges.strike(level, bare.above());
				return new int[] {arced.ordinal(), ConductiveCopper.signalAt(level, bare.east(3)),
					level.getBlockState(bare.east(2).north().above()).is(Blocks.FIRE) ? 1 : 0};
			});
			check(struck[0] == Surges.Outcome.ARCED.ordinal(), "lightning on a bare line " + Surges.Outcome.values()[struck[0]] + " instead of arcing");
			check(struck[1] >= ConductiveCopper.SHOCKS, "copper three blocks from a struck rod carried " + struck[1] + ", not high voltage");
			check(struck[2] == 1, "planks beside copper handing lightning's 31 to a lamp did not catch");

			// Carpet: dry insulates; water beside it, or rain on it, soaks it.
			BlockPos carpet = origin.south(20).east(1), wetCarpet = origin.south(22).east(1);
			// A biome where it rains, whatever the spawn's is.
			server.runOnServer(s -> command(s, "fillbiome " + (carpet.getX() - 1) + " " + (carpet.getY() - 1) + " " + (carpet.getZ() - 1) + " "
				+ (carpet.getX() + 3) + " " + (carpet.getY() + 4) + " " + (wetCarpet.getZ() + 1) + " minecraft:plains"));
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (BlockPos at : new BlockPos[] {carpet, wetCarpet}) {
					level.setBlockAndUpdate(at, copper);
					level.setBlockAndUpdate(at.above(), Blocks.CARPET.white().defaultBlockState());
					// And a wool block beside each, on copper, soaked or dry as its carpet is.
					level.setBlockAndUpdate(at.east(2), copper);
					level.setBlockAndUpdate(at.east(2).above(), Blocks.WOOL.white().defaultBlockState());
				}
				level.setBlockAndUpdate(wetCarpet.above().east(), Blocks.WATER.defaultBlockState());
			});
			check(!soaked(server, carpet.above()), "dry carpet under a clear sky counted as soaked");
			check(soaked(server, wetCarpet.above()), "carpet beside water did not count as soaked");
			check(!soaked(server, carpet.east(2).above()), "a dry wool block counted as soaked");
			check(soaked(server, wetCarpet.east(2).above()), "a wool block beside water did not count as soaked");
			// Rain comes on over a second or so, not at once.
			server.runOnServer(s -> command(s, "weather rain"));
			context.waitTicks(60);
			boolean raining = server.computeOnServer(s -> s.overworld().isRainingAt(carpet.above(2)));
			check(raining, "it did not rain on the plains lane");
			check(soaked(server, carpet.above()), "carpet out in the rain did not count as soaked");
			check(soaked(server, carpet.east(2).above()), "a wool block out in the rain did not count as soaked");
			// And goes off as slowly.
			server.runOnServer(s -> command(s, "weather clear"));
			context.waitTicks(80);
			boolean cleared = server.computeOnServer(s -> !s.overworld().isRaining());
			check(cleared, "the rain had not cleared four seconds after it was stopped");

			// Black concrete in the noon sun warms the copper beside it; under a roof it does not.
			BlockPos sun = origin.south(25), shade = origin.south(28);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (BlockPos at : new BlockPos[] {sun, shade}) {
					level.setBlockAndUpdate(at.east(1), Blocks.CONCRETE.black().defaultBlockState());
					level.setBlockAndUpdate(at.east(2), copper);
				}
				level.setBlockAndUpdate(shade.east(1).above(2), Blocks.STONE.defaultBlockState());
			});
			int sunlit = server.computeOnServer(s -> Heat.at(s.overworld(), sun.east(2)));
			int shaded = server.computeOnServer(s -> Heat.at(s.overworld(), shade.east(2)));
			check(sunlit == Heat.SUN, "copper beside black concrete in the noon sun read " + sunlit + ", not " + Heat.SUN);
			check(shaded == 0, "copper beside black concrete under a roof read " + shaded + ", not 0");

			// Five oxidized copper to a lamp, the first touching packed ice and black concrete. In the
			// sun the concrete's warmth cancels the chill and the lamp gets nothing; after dark the
			// first block is cold, costs one less, and a 1 reaches the lamp. Nothing touches the line
			// between: only the sky changes.
			BlockPos dusk = origin.south(33);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (int i = 1; i <= 5; i++) level.setBlockAndUpdate(dusk.east(i), Blocks.COPPER_BLOCK.waxed().oxidized().defaultBlockState());
				level.setBlockAndUpdate(dusk.east(6), Blocks.REDSTONE_LAMP.defaultBlockState());
				level.setBlockAndUpdate(dusk.east(1).north(), Blocks.PACKED_ICE.defaultBlockState());
				level.setBlockAndUpdate(dusk.east(1).south(), Blocks.CONCRETE.black().defaultBlockState());
				level.setBlockAndUpdate(dusk, Blocks.REDSTONE_BLOCK.defaultBlockState());
			});
			context.waitTicks(30);
			check(!lit(server, dusk.east(6)), "the sun-warmed line lit its lamp at noon");
			server.runOnServer(s -> command(s, "time set midnight"));
			context.waitTicks(30);
			check(lit(server, dusk.east(6)), "the line did not change when the sun went down");
			server.runOnServer(s -> command(s, "time set noon"));
		}
		context.waitTicks(10);
	}

	private static boolean lit(TestServerContext server, BlockPos lamp) {
		return server.computeOnServer(s -> s.overworld().getBlockState(lamp).getValue(net.minecraft.world.level.block.RedstoneLampBlock.LIT));
	}

	private static boolean soaked(TestServerContext server, BlockPos pos) {
		return server.computeOnServer(s -> Shocks.soaked(s.overworld(), pos, s.overworld().getBlockState(pos)));
	}

	private static void command(net.minecraft.server.MinecraftServer s, String command) {
		s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withSuppressedOutput(), command);
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
