package justfatlard.conductive_copper.gametest;

import justfatlard.conductive_copper.ConductiveCopper;
import justfatlard.conductive_copper.block.MetalSlabs;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * The conductors that are not copper blocks: iron bars, chains and rails losing three a block,
 * copper bars and chains weathering as copper does, gold and iron slabs, and water: fresh, flowing,
 * salt, and soured by potent sulfur; and ice, which carries nothing.
 *
 * <p>Full level only. Each lane is built in the sky over the spawn, between stone walls so the
 * water in the water lanes stays where it was put.
 */
public final class MetalsAndWater implements FabricClientGameTest {

	private static final int SETTLE = 8;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equals(System.getProperty("pandorical.test.level", "smoke"))) return;

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			BlockPos spawn = server.computeOnServer(s -> connection.getServerPlayer().blockPosition());
			BlockPos origin = new BlockPos(spawn.getX() - 12, 200, spawn.getZ() - 12);

			// Every lane is a trench one wide in a slab of stone, so water poured into one stays.
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (int x = -1; x <= 16; x++) for (int z = -1; z <= 35; z++) {
					level.setBlockAndUpdate(origin.offset(x, -1, z), Blocks.STONE.defaultBlockState());
					level.setBlockAndUpdate(origin.offset(x, 0, z), (z % 2 == 0 ? Blocks.AIR : Blocks.STONE).defaultBlockState());
					for (int y = 1; y <= 2; y++) level.setBlockAndUpdate(origin.offset(x, y, z), Blocks.AIR.defaultBlockState());
				}
			});
			context.waitTicks(SETTLE);

			wireAfter(context, server, origin, 3, Blocks.IRON_BARS.defaultBlockState(), 6, "three iron bars");
			wireAfter(context, server, origin.south(2), 2, Blocks.IRON_CHAIN.defaultBlockState(), 9, "two iron chains");
			wireAfter(context, server, origin.south(4), 1, Blocks.RAIL.defaultBlockState(), 12, "a rail");
			wireAfter(context, server, origin.south(6), 4, Blocks.COPPER_CHAIN.weathering().unaffected().defaultBlockState(), 15, "four copper chains");
			wireAfter(context, server, origin.south(8), 2, Blocks.COPPER_BARS.weathering().exposed().defaultBlockState(), 13, "two exposed copper bars");
			wireAfter(context, server, origin.south(10), 10, MetalSlabs.GOLD_SLAB.defaultBlockState(), 15, "ten gold slabs");
			wireAfter(context, server, origin.south(12), 2, MetalSlabs.IRON_SLAB.defaultBlockState(), 9, "two iron slabs");

			// Three blocks of fresh water carry a signal, losing four each; the fourth eats what is left.
			BlockPos w = origin.south(14);
			BlockPos far = origin.south(16);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				line(level, w.east(), 3, Blocks.WATER.defaultBlockState());
				level.setBlockAndUpdate(w.east(4), Blocks.REDSTONE_LAMP.defaultBlockState());
				level.setBlockAndUpdate(w, Blocks.REDSTONE_BLOCK.defaultBlockState());
				line(level, far.east(), 4, Blocks.WATER.defaultBlockState());
				level.setBlockAndUpdate(far.east(5), Blocks.REDSTONE_LAMP.defaultBlockState());
				level.setBlockAndUpdate(far, Blocks.REDSTONE_BLOCK.defaultBlockState());
			});
			context.waitTicks(SETTLE);
			int third = server.computeOnServer(s -> ConductiveCopper.signalAt(s.overworld(), w.east(3)));
			check(third == 3, "the third block of water carried " + third + ", not 3");
			check(lit(server, w.east(4)), "a signal across three blocks of water did not light the lamp");
			check(!lit(server, far.east(5)), "a signal crossed four blocks of water");

			// Copper holding water conducts through its water as well: a bottom slab, which carries
			// nothing upward dry, lights a lamp standing on it once it is waterlogged.
			BlockPos dry = origin.south(18);
			BlockPos wet = origin.south(20);
			BlockState slab = Blocks.CUT_COPPER_SLAB.weathering().unaffected().defaultBlockState()
				.setValue(BlockStateProperties.SLAB_TYPE, SlabType.BOTTOM);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(dry.east(), slab);
				level.setBlockAndUpdate(dry.east().above(), Blocks.REDSTONE_LAMP.defaultBlockState());
				level.setBlockAndUpdate(dry, Blocks.REDSTONE_BLOCK.defaultBlockState());
				level.setBlockAndUpdate(wet.east(), slab.setValue(BlockStateProperties.WATERLOGGED, true));
				level.setBlockAndUpdate(wet.east().above(), Blocks.REDSTONE_LAMP.defaultBlockState());
				level.setBlockAndUpdate(wet, Blocks.REDSTONE_BLOCK.defaultBlockState());
			});
			context.waitTicks(SETTLE);
			check(!lit(server, dry.east().above()), "a dry bottom slab carried a signal up into the lamp on it");
			check(lit(server, wet.east().above()), "a waterlogged bottom slab did not carry a signal up through its water");

			// Water held by a block that does not conduct carries nothing: a waterlogged stone slab.
			BlockPos stone = origin.south(22);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(stone.east(), Blocks.STONE_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true));
				level.setBlockAndUpdate(stone.east(2), Blocks.REDSTONE_LAMP.defaultBlockState());
				level.setBlockAndUpdate(stone, Blocks.REDSTONE_BLOCK.defaultBlockState());
			});
			context.waitTicks(SETTLE);
			check(!lit(server, stone.east(2)), "a waterlogged stone slab carried a signal");

			// Water touching potent sulfur loses two a block: seven carry, the eighth does not.
			BlockPos acid = origin.south(24);
			BlockPos acidFar = origin.south(26);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (BlockPos lane : new BlockPos[] {acid, acidFar}) {
					line(level, lane.east().below(), 8, Blocks.POTENT_SULFUR.defaultBlockState());
				}
				line(level, acid.east(), 7, Blocks.WATER.defaultBlockState());
				level.setBlockAndUpdate(acid.east(8), Blocks.REDSTONE_LAMP.defaultBlockState());
				level.setBlockAndUpdate(acid, Blocks.REDSTONE_BLOCK.defaultBlockState());
				line(level, acidFar.east(), 8, Blocks.WATER.defaultBlockState());
				level.setBlockAndUpdate(acidFar.east(9), Blocks.REDSTONE_LAMP.defaultBlockState());
				level.setBlockAndUpdate(acidFar, Blocks.REDSTONE_BLOCK.defaultBlockState());
			});
			context.waitTicks(SETTLE);
			check(lit(server, acid.east(8)), "a signal across seven blocks of sulfur water did not light the lamp");
			check(!lit(server, acidFar.east(9)), "a signal crossed eight blocks of sulfur water");

			// Flowing water closes a gap between two copper blocks: a leak alarm.
			BlockPos leak = origin.south(28);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(leak.east(), Blocks.COPPER_BLOCK.weathering().unaffected().defaultBlockState());
				level.setBlockAndUpdate(leak.east(3), Blocks.COPPER_BLOCK.weathering().unaffected().defaultBlockState());
				level.setBlockAndUpdate(leak.east(4), Blocks.REDSTONE_LAMP.defaultBlockState());
				level.setBlockAndUpdate(leak, Blocks.REDSTONE_BLOCK.defaultBlockState());
				// A glass cup over the gap, so the water poured in falls into it and nowhere else.
				for (BlockPos rim : new BlockPos[] {leak.east().above(), leak.east(3).above(),
						leak.east(2).above().north(), leak.east(2).above().south()}) {
					level.setBlockAndUpdate(rim, Blocks.GLASS.defaultBlockState());
				}
			});
			context.waitTicks(SETTLE);
			check(!lit(server, leak.east(4)), "two copper blocks lit the lamp across a dry gap");
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(leak.east(2).above(), Blocks.WATER.defaultBlockState()));
			context.waitTicks(SETTLE * 2);
			boolean flowing = server.computeOnServer(s -> !s.overworld().getBlockState(leak.east(2)).getFluidState().isSource()
				&& s.overworld().getBlockState(leak.east(2)).is(Blocks.WATER));
			check(flowing, "the water poured over the gap did not flow down into it");
			check(lit(server, leak.east(4)), "flowing water in the gap did not carry the signal across");

			// Ocean water loses three a block: four carry, the fifth eats what is left. The lanes are
			// made ocean for the test, since the spawn is not.
			BlockPos sea = origin.south(30);
			BlockPos seaFar = origin.south(32);
			server.runOnServer(s -> s.getCommands().performPrefixedCommand(s.createCommandSourceStack(),
				"fillbiome " + sea.getX() + " " + (sea.getY() - 1) + " " + sea.getZ() + " "
					+ (seaFar.getX() + 8) + " " + (seaFar.getY() + 1) + " " + seaFar.getZ() + " minecraft:ocean"));
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				line(level, sea.east(), 4, Blocks.WATER.defaultBlockState());
				level.setBlockAndUpdate(sea.east(5), Blocks.REDSTONE_LAMP.defaultBlockState());
				level.setBlockAndUpdate(sea, Blocks.REDSTONE_BLOCK.defaultBlockState());
				line(level, seaFar.east(), 5, Blocks.WATER.defaultBlockState());
				level.setBlockAndUpdate(seaFar.east(6), Blocks.REDSTONE_LAMP.defaultBlockState());
				level.setBlockAndUpdate(seaFar, Blocks.REDSTONE_BLOCK.defaultBlockState());
			});
			context.waitTicks(SETTLE);
			int fourth = server.computeOnServer(s -> ConductiveCopper.signalAt(s.overworld(), sea.east(4)));
			check(fourth == 3, "the fourth block of ocean water carried " + fourth + ", not 3");
			check(lit(server, sea.east(5)), "a signal across four blocks of ocean water did not light the lamp");
			check(!lit(server, seaFar.east(6)), "a signal crossed five blocks of ocean water");

			// Ice carries nothing.
			BlockPos ice = origin.south(34);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(ice.east(), Blocks.ICE.defaultBlockState());
				level.setBlockAndUpdate(ice.east(2), Blocks.REDSTONE_LAMP.defaultBlockState());
				level.setBlockAndUpdate(ice, Blocks.REDSTONE_BLOCK.defaultBlockState());
			});
			context.waitTicks(SETTLE);
			check(!lit(server, ice.east(2)), "a signal crossed a block of ice");
		}
		context.waitTicks(10);
	}

	/** A redstone block, {@code count} of the conductor, and wire reading {@code expected} at the end. */
	private static void wireAfter(ClientGameTestContext context, TestServerContext server, BlockPos start,
			int count, BlockState conductor, int expected, String what) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			line(level, start.east(), count, conductor);
			level.setBlockAndUpdate(start.east(count + 1), Blocks.REDSTONE_WIRE.defaultBlockState());
			level.setBlockAndUpdate(start, Blocks.REDSTONE_BLOCK.defaultBlockState());
		});
		context.waitTicks(SETTLE);
		int read = server.computeOnServer(s -> s.overworld().getBlockState(start.east(count + 1)).getValue(BlockStateProperties.POWER));
		check(read == expected, "wire after " + what + " read " + read + ", not " + expected);
	}

	private static void line(ServerLevel level, BlockPos start, int length, BlockState state) {
		for (int i = 0; i < length; i++) level.setBlockAndUpdate(start.east(i), state);
	}

	private static boolean lit(TestServerContext server, BlockPos pos) {
		return server.computeOnServer(s -> s.overworld().getBlockState(pos).getValue(BlockStateProperties.LIT));
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
