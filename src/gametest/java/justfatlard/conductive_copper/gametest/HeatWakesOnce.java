package justfatlard.conductive_copper.gametest;

import justfatlard.conductive_copper.ConductiveCopper;
import justfatlard.conductive_copper.HeatChanges;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * Heat changing on a floor of copper bigger than one walk reaches, under water, is a few walks and not
 * one from every block of it, and so is a block of it broken, put back, or nine blown out at once. Each
 * walk asks the line for its signal a few times, and not again for every lamp and every block under water.
 * Bubbles still rise over the whole live floor and its lamps light, and both end when it goes dead.
 */
public final class HeatWakesOnce implements FabricClientGameTest {
	/** The floor is a little over two walks' worth; each ragged edge may want another. */
	private static final int FEW = 24;
	/** Asked for its signal, at the very most this often for one change: once for each block of it would be past 2000. */
	private static final int ASKED = 400;

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "conductive_copper", session -> {
			floor(session, 10, 10);
			floor(session, 24, 20);
		});
	}

	/** One walk holds the small floor whole, with its water, and not the large one, where a signal is only followed so far. */
	private static void floor(Smoke.Session session, int size, int up) {
		boolean whole = 2 * size * size < ConductiveCopper.MAX_NETWORK_SIZE;
		int near = whole ? size : 1;
		BlockPos[] at = new BlockPos[1];
		session.onServer(server -> {
			ServerLevel level = server.overworld();
			BlockPos floor = session.player().blockPosition().offset(3, up, -size / 2);
			at[0] = floor;
			for (int x = -1; x <= size; x++) for (int z = -1; z <= size; z++) {
				boolean wall = x < 0 || z < 0 || x == size || z == size;
				level.setBlockAndUpdate(floor.offset(x, -1, z), Blocks.GLASS.defaultBlockState());
				level.setBlockAndUpdate(floor.offset(x, 1, z), (wall ? Blocks.GLASS : Blocks.WATER).defaultBlockState());
				level.setBlockAndUpdate(floor.offset(x, 0, z), (wall ? Blocks.GLASS
					: lamp(x, z) ? Blocks.COPPER_BULB.weathering().unaffected() : Blocks.COPPER_BLOCK.weathering().unaffected()).defaultBlockState());
			}
			// Something that could feed it and does not, as a chamber's buttons are.
			level.setBlockAndUpdate(floor.offset(size, 0, size / 2), Blocks.TARGET.defaultBlockState());
		});
		session.waitTicks(5);

		int[] walks = new int[5];
		long[] asked = new long[5];
		long[] took = new long[5];
		session.onServer(server -> {
			heat(server.overworld(), at[0], size, walks, asked, took, 0);
			server.overworld().setBlockAndUpdate(at[0].offset(0, 0, -1), Blocks.REDSTONE_BLOCK.defaultBlockState());
		});
		session.waitTicks(5);
		session.onServer(server -> {
			ServerLevel level = server.overworld();
			heat(level, at[0], size, walks, asked, took, 1);
			for (int x = 0; x < near; x++) for (int z = 0; z < near; z++) {
				BlockPos pos = at[0].offset(x, 0, z);
				if (!level.getBlockState(pos.above()).is(Blocks.BUBBLE_COLUMN)) throw new AssertionError("no bubbles over the live end of the floor at " + x + " " + z);
				if (lamp(x, z) && !level.getBlockState(pos).getValue(BlockStateProperties.POWERED)) throw new AssertionError("a lamp in the live end heard nothing at " + x + " " + z);
			}
			level.setBlockAndUpdate(at[0].offset(0, 0, -1), Blocks.GLASS.defaultBlockState());
		});
		session.waitTicks(5);
		session.onServer(server -> {
			ServerLevel level = server.overworld();
			for (int x = 0; x < size; x++) for (int z = 0; z < size; z++) {
				BlockPos pos = at[0].offset(x, 0, z);
				if (level.getBlockState(pos.above()).is(Blocks.BUBBLE_COLUMN)) throw new AssertionError("the bubbles stayed when the line went dead at " + x + " " + z);
				if (lamp(x, z) && level.getBlockState(pos).getValue(BlockStateProperties.POWERED)) throw new AssertionError("a lamp stayed powered when the line went dead at " + x + " " + z);
			}
		});
		BlockState copper = Blocks.COPPER_BLOCK.weathering().unaffected().defaultBlockState(), air = Blocks.AIR.defaultBlockState();
		session.onServer(server -> {
			ServerLevel level = server.overworld();
			BlockPos middle = at[0].offset(size / 2, 0, size / 2);
			change(level, walks, asked, took, 2, () -> level.setBlockAndUpdate(middle, air));
			change(level, walks, asked, took, 3, () -> level.setBlockAndUpdate(middle, copper));
			change(level, walks, asked, took, 4, () -> {
				for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) level.setBlockAndUpdate(middle.offset(x, 0, z), air);
			});
		});
		String[] what = {"dead", "live", "one broken", "one put back", "nine blown out"};
		for (int i = 0; i < walks.length; i++) {
			System.out.printf("[conductive-copper test] a floor of %d blocks, %s: %d walks for the heat, asked %d times, %d ms in all%n", size * size, what[i], walks[i], asked[i], took[i]);
		}
		for (int i = 0; i < walks.length; i++) {
			if (walks[i] < 1 || walks[i] > FEW) throw new AssertionError(what[i] + ": the floor was walked " + walks[i] + " times, not 1 to " + FEW);
			// A line seen whole is asked once for what is live in it, not once for each block.
			int most = whole && i == 1 ? size * size / 2 : ASKED;
			if ((whole || i != 1) && asked[i] > most) throw new AssertionError(what[i] + ": the floor was asked for its signal " + asked[i] + " times, not " + most);
		}
	}

	private static boolean lamp(int x, int z) {
		return x % 4 == 2 && z % 4 == 2;
	}

	private static void heat(ServerLevel level, BlockPos floor, int size, int[] walks, long[] asked, long[] took, int which) {
		change(level, walks, asked, took, which, () -> {
			for (int x = 0; x < size; x++) for (int z = 0; z < size; z++) HeatChanges.changed(level, floor.offset(x, 0, z));
		});
	}

	private static void change(ServerLevel level, int[] walks, long[] asked, long[] took, int which, Runnable change) {
		long start = System.nanoTime(), before = ConductiveCopper.signalWalks();
		change.run();
		walks[which] = HeatChanges.tick(level);
		asked[which] = ConductiveCopper.signalWalks() - before;
		took[which] = (System.nanoTime() - start) / 1_000_000;
	}
}
