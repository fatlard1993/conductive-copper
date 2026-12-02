package justfatlard.conductive_copper.gametest;

import java.util.ArrayList;
import java.util.List;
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
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * A copper network answering at once to a change in itself or in what touches it, with nothing
 * else nudging it: a block of copper mined out of a line, placed to join two, scraped or
 * weathered; a block a lever powers beside the copper; and a source touching only a copper bulb
 * in the line.
 *
 * <p>Every lane runs and the failures are reported together. Full level only.
 */
public final class NetworkChanges implements FabricClientGameTest {

	private static final int SETTLE = 8;
	private static final Block COPPER = Blocks.COPPER_BLOCK.weathering().unaffected();
	private static final Block OXIDIZED_COPPER = Blocks.COPPER_BLOCK.weathering().oxidized();

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equals(System.getProperty("pandorical.test.level", "smoke"))) return;

		List<String> failures = new ArrayList<>();
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			BlockPos spawn = server.computeOnServer(s -> connection.getServerPlayer().blockPosition());
			BlockPos origin = new BlockPos(spawn.getX() - 12, 200, spawn.getZ() - 12);

			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (int x = -1; x <= 12; x++) for (int z = -1; z <= 20; z++) {
					level.setBlockAndUpdate(origin.offset(x, -1, z), Blocks.STONE.defaultBlockState());
					for (int y = 0; y <= 2; y++) level.setBlockAndUpdate(origin.offset(x, y, z), Blocks.AIR.defaultBlockState());
				}
			});
			context.waitTicks(SETTLE);

			// Mining a block out of a powered line puts its lamp out.
			BlockPos cut = origin;
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				line(level, cut.east(), 3, COPPER);
				level.setBlockAndUpdate(cut.east(4), Blocks.REDSTONE_LAMP.defaultBlockState());
				level.setBlockAndUpdate(cut, Blocks.REDSTONE_BLOCK.defaultBlockState());
			});
			context.waitTicks(SETTLE);
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(cut.east(2), Blocks.AIR.defaultBlockState()));
			context.waitTicks(SETTLE);
			if (lit(server, cut.east(4))) failures.add("mining a block out of a powered line left its lamp lit");

			// Placing the block that joins a quiet line to a powered one lights its lamp.
			BlockPos join = origin.south(2);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				line(level, join.east(), 2, COPPER);
				line(level, join.east(4), 2, COPPER);
				level.setBlockAndUpdate(join.east(6), Blocks.REDSTONE_LAMP.defaultBlockState());
				level.setBlockAndUpdate(join, Blocks.REDSTONE_BLOCK.defaultBlockState());
			});
			context.waitTicks(SETTLE);
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(join.east(5).above(), Blocks.GLASS.defaultBlockState()));
			context.waitTicks(SETTLE);
			if (lit(server, join.east(6))) failures.add("a line not yet joined to its source lit its lamp");
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(join.east(3), COPPER.defaultBlockState()));
			context.waitTicks(SETTLE);
			if (!lit(server, join.east(6))) failures.add("placing the block that joins two lines did not light the lamp");

			// A block in the line weathering costs the wire at its end, and scraping it back gives it back.
			BlockPos weather = origin.south(4);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				line(level, weather.east(), 3, COPPER);
				level.setBlockAndUpdate(weather.east(4), Blocks.REDSTONE_WIRE.defaultBlockState());
				level.setBlockAndUpdate(weather, Blocks.REDSTONE_BLOCK.defaultBlockState());
			});
			context.waitTicks(SETTLE);
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(weather.east(2), OXIDIZED_COPPER.defaultBlockState()));
			context.waitTicks(SETTLE);
			int weathered = power(server, weather.east(4));
			if (weathered != 12) failures.add("wire after a block of the line oxidised read " + weathered + ", not 12");
			server.runOnServer(s -> s.overworld().setBlock(weather.east(2), COPPER.defaultBlockState(), Block.UPDATE_ALL_IMMEDIATE));
			context.waitTicks(SETTLE);
			int scraped = power(server, weather.east(4));
			if (scraped != 15) failures.add("wire after scraping the block back read " + scraped + ", not 15");

			// A block a lever powers, beside the copper, powers the line as it would dust.
			BlockPos stone = origin.south(6);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(stone.east(), Blocks.STONE.defaultBlockState());
				level.setBlockAndUpdate(stone, Blocks.LEVER.defaultBlockState()
					.setValue(BlockStateProperties.ATTACH_FACE, AttachFace.WALL)
					.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST));
				line(level, stone.east(2), 2, COPPER);
				level.setBlockAndUpdate(stone.east(4), Blocks.REDSTONE_LAMP.defaultBlockState());
			});
			context.waitTicks(SETTLE);
			server.runOnServer(s -> pull(s.overworld(), stone));
			context.waitTicks(SETTLE);
			if (!lit(server, stone.east(4))) failures.add("a block a lever powers did not power the copper beside it");
			server.runOnServer(s -> pull(s.overworld(), stone));
			context.waitTicks(SETTLE);
			if (lit(server, stone.east(4))) failures.add("turning the lever off left the lamp past the powered block lit");

			// A lever touching only a copper bulb in the line powers the rest of it.
			BlockPos bulb = origin.south(8);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(bulb, Blocks.LEVER.defaultBlockState()
					.setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR));
				level.setBlockAndUpdate(bulb.east(), Blocks.COPPER_BULB.weathering().unaffected().defaultBlockState());
				line(level, bulb.east(2), 2, COPPER);
				level.setBlockAndUpdate(bulb.east(4), Blocks.REDSTONE_LAMP.defaultBlockState());
			});
			context.waitTicks(SETTLE);
			server.runOnServer(s -> pull(s.overworld(), bulb));
			context.waitTicks(SETTLE);
			if (!lit(server, bulb.east(4))) failures.add("a lever touching only a copper bulb did not power the line past it");
			server.runOnServer(s -> pull(s.overworld(), bulb));
			context.waitTicks(SETTLE);
			if (lit(server, bulb.east(4))) failures.add("turning off the lever at the bulb left the line's lamp lit");

			// Dust the copper lights, lying on a block beside the copper, does not keep the line lit
			// once its source is gone.
			BlockPos loop = origin.south(10);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				line(level, loop.east(), 2, COPPER);
				level.setBlockAndUpdate(loop.east(2).above(), COPPER.defaultBlockState());
				level.setBlockAndUpdate(loop.east(3), Blocks.STONE.defaultBlockState());
				level.setBlockAndUpdate(loop.east(3).above(), Blocks.REDSTONE_WIRE.defaultBlockState());
				level.setBlockAndUpdate(loop.east().south(), Blocks.REDSTONE_LAMP.defaultBlockState());
				level.setBlockAndUpdate(loop, Blocks.REDSTONE_BLOCK.defaultBlockState());
			});
			context.waitTicks(SETTLE);
			int carried = power(server, loop.east(3).above());
			if (carried == 0 || !lit(server, loop.east().south())) failures.add("the looped line did not light: dust read " + carried);
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(loop, Blocks.AIR.defaultBlockState()));
			context.waitTicks(SETTLE);
			if (lit(server, loop.east().south())) failures.add("dust lit by copper, on a block beside it, kept the line lit after its source was mined");

			// A sticky piston pushing a block of copper into the gap between a powered line and a
			// quiet one lights the lamp, and pulling it back out puts it out.
			BlockPos gap = origin.south(12);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(gap.east(), COPPER.defaultBlockState());
				level.setBlockAndUpdate(gap.east(3), COPPER.defaultBlockState());
				level.setBlockAndUpdate(gap.east(4), Blocks.REDSTONE_LAMP.defaultBlockState());
				level.setBlockAndUpdate(gap.east(2).south(), COPPER.defaultBlockState());
				level.setBlockAndUpdate(gap.east(2).south(2), Blocks.STICKY_PISTON.defaultBlockState()
					.setValue(BlockStateProperties.FACING, Direction.NORTH));
				level.setBlockAndUpdate(gap, Blocks.REDSTONE_BLOCK.defaultBlockState());
			});
			context.waitTicks(SETTLE);
			if (lit(server, gap.east(4))) failures.add("a lamp lit before the piston pushed copper into the gap");
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(gap.east(2).south(3), Blocks.REDSTONE_BLOCK.defaultBlockState()));
			context.waitTicks(SETTLE);
			if (!COPPER.equals(server.computeOnServer(s -> s.overworld().getBlockState(gap.east(2)).getBlock()))) {
				failures.add("the piston did not push the copper into the gap");
			} else if (!lit(server, gap.east(4))) {
				failures.add("copper pushed into the gap by a piston did not light the lamp");
			}
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(gap.east(2).south(3), Blocks.AIR.defaultBlockState()));
			context.waitTicks(SETTLE);
			if (lit(server, gap.east(4))) failures.add("copper pulled out of the gap by a sticky piston left the lamp lit");

			// A piston beside a copper line pushes when the line is powered and draws back when it is not.
			BlockPos drive = origin.south(17);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				line(level, drive.east(), 3, COPPER);
				level.setBlockAndUpdate(drive.east(4), Blocks.PISTON.defaultBlockState()
					.setValue(BlockStateProperties.FACING, Direction.UP));
			});
			context.waitTicks(SETTLE);
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(drive, Blocks.REDSTONE_BLOCK.defaultBlockState()));
			context.waitTicks(SETTLE);
			if (!extended(server, drive.east(4))) failures.add("a piston beside a powered copper line did not push");
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(drive, Blocks.AIR.defaultBlockState()));
			context.waitTicks(SETTLE);
			if (extended(server, drive.east(4))) failures.add("a piston beside a copper line stayed pushed after its source was mined");

			// A piston the line powers, through a block of it at the piston's side, pushing another
			// block of that line away cuts it: the lamp past the cut goes out. (A piston never takes
			// power through its face, so the block it pushes is not what powers it.)
			BlockPos shove = origin.south(19);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				line(level, shove.east(), 3, COPPER);
				level.setBlockAndUpdate(shove.east(4), Blocks.REDSTONE_LAMP.defaultBlockState());
				level.setBlockAndUpdate(shove.east(1).north(), COPPER.defaultBlockState());
				level.setBlockAndUpdate(shove.east(2).north(), Blocks.PISTON.defaultBlockState()
					.setValue(BlockStateProperties.FACING, Direction.SOUTH));
			});
			context.waitTicks(SETTLE);
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(shove, Blocks.REDSTONE_BLOCK.defaultBlockState()));
			context.waitTicks(SETTLE);
			if (server.computeOnServer(s -> s.overworld().getBlockState(shove.east(2)).is(COPPER))) {
				failures.add("the piston the line powers did not push its copper away");
			} else if (lit(server, shove.east(4))) {
				failures.add("a line cut by its own piston left the lamp past the cut lit");
			}
		}
		context.waitTicks(10);
		if (!failures.isEmpty()) throw new AssertionError(String.join("; ", failures));
	}

	private static void pull(ServerLevel level, BlockPos pos) {
		((LeverBlock) Blocks.LEVER).pull(level.getBlockState(pos), level, pos, null);
	}

	private static void line(ServerLevel level, BlockPos start, int length, Block block) {
		for (int i = 0; i < length; i++) level.setBlockAndUpdate(start.east(i), block.defaultBlockState());
	}

	private static boolean lit(TestServerContext server, BlockPos pos) {
		return server.computeOnServer(s -> s.overworld().getBlockState(pos).getValue(BlockStateProperties.LIT));
	}

	private static boolean extended(TestServerContext server, BlockPos pos) {
		return server.computeOnServer(s -> s.overworld().getBlockState(pos).getValue(BlockStateProperties.EXTENDED));
	}

	private static int power(TestServerContext server, BlockPos pos) {
		return server.computeOnServer(s -> s.overworld().getBlockState(pos).getValue(BlockStateProperties.POWER));
	}
}
