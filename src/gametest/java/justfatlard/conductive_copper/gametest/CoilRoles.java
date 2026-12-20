package justfatlard.conductive_copper.gametest;

import justfatlard.conductive_copper.Coils;
import justfatlard.conductive_copper.ConductiveCopper;
import justfatlard.conductive_copper.Heat;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What a coil does that a capacitor cannot.
 *
 * <ul>
 * <li>Kick: a coil of one turn fed 9, its feed cut, gives its far line sixteen a moment, past
 * anything redstone makes, while redstone reading that line sees fifteen.
 * <li>Transformer: two coils on one column of iron, an unringed iron block between them. Feeding
 * the lower one pulses the upper one's line, a steady feed leaves it dark, cutting it pulses again;
 * a lower coil of one turn fed 6 pulses an upper coil of two turns 12, and fed 15 pulses it only
 * 17, the most two turns hold.
 * <li>Induction: a coil fed 15 keeps its iron at 7, warm and not hot, melting the snow on it; a
 * furnace against it with ore and no fuel stays cold; cut, the iron cools.
 * <li>No signal from nothing: a coil whose only feed is a thermocouple on its own iron, started
 * once by a redstone block, dies away to nothing once the block goes.
 * </ul>
 *
 * <p>Full level only.
 */
public final class CoilRoles implements FabricClientGameTest {
	private static final BlockState COPPER = Blocks.COPPER_BLOCK.waxed().unaffected().defaultBlockState();
	private static final BlockState OXIDIZED = Blocks.COPPER_BLOCK.waxed().oxidized().defaultBlockState();
	private static final BlockState IRON = Blocks.IRON_BLOCK.defaultBlockState();

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equals(System.getProperty("pandorical.test.level", "smoke"))) return;

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			BlockPos spawn = server.computeOnServer(s -> connection.getServerPlayer().blockPosition());
			BlockPos origin = new BlockPos(spawn.getX() - 10, 200, spawn.getZ() - 10);
			BlockPos kick = origin, pair = origin.south(5), ratio = origin.south(10), warm = origin.south(15), loop = origin.south(20), stepUp = origin.south(25), far = origin.south(30);

			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (int x = -1; x <= 12; x++) for (int z = -2; z <= 33; z++) for (int y = -4; y <= 5; y++) {
					level.setBlockAndUpdate(origin.offset(x, y, z), (y == -1 || y == -4 ? Blocks.STONE : Blocks.AIR).defaultBlockState());
				}
				// Kick: redstone block, two oxidized copper, the ring around x 4, copper past it.
				level.setBlockAndUpdate(kick.east(1), OXIDIZED);
				level.setBlockAndUpdate(kick.east(2), OXIDIZED);
				coil(level, kick.east(4));
				level.setBlockAndUpdate(kick.east(6), COPPER);

				// Transformer: one turn below, a bare iron between, one turn above, fed at the bottom.
				coil(level, pair.east(4));
				level.setBlockAndUpdate(pair.east(4).above(), IRON);
				coil(level, pair.east(4).above(2));
				level.setBlockAndUpdate(pair.east(2), COPPER);
				level.setBlockAndUpdate(pair.east(6).above(2), COPPER);

				// The same, two turns above, fed 6 through three oxidized copper.
				coil(level, ratio.east(4));
				level.setBlockAndUpdate(ratio.east(4).above(), IRON);
				coil(level, ratio.east(4).above(2));
				coil(level, ratio.east(4).above(3));
				for (int i = 0; i <= 2; i++) level.setBlockAndUpdate(ratio.east(i), OXIDIZED);
				level.setBlockAndUpdate(ratio.east(6).above(2), COPPER);

				// Stepping up past redstone: one turn below fed a full 15, two turns above.
				coil(level, stepUp.east(4));
				level.setBlockAndUpdate(stepUp.east(4).above(), IRON);
				coil(level, stepUp.east(4).above(2));
				coil(level, stepUp.east(4).above(3));
				level.setBlockAndUpdate(stepUp.east(2), COPPER);
				level.setBlockAndUpdate(stepUp.east(6).above(2), COPPER);

				// Far: three turns above step 15 up to 18, then a line costing 16, past redstone's own reach.
				coil(level, far.east(4));
				level.setBlockAndUpdate(far.east(4).above(), IRON);
				for (int y = 2; y <= 4; y++) coil(level, far.east(4).above(y));
				level.setBlockAndUpdate(far.east(2), COPPER);
				for (int x = 6; x <= 10; x++) level.setBlockAndUpdate(far.east(x).above(2), OXIDIZED);
				level.setBlockAndUpdate(far.east(11).above(2), Blocks.COPPER_BLOCK.waxed().exposed().defaultBlockState());

				// Induction: a coil, snow on its iron, a furnace with ore under it.
				coil(level, warm.east(4));
				level.setBlockAndUpdate(warm.east(2), COPPER);
				level.setBlockAndUpdate(warm.east(4).above(), Blocks.SNOW.defaultBlockState());
				level.setBlockAndUpdate(warm.east(4).below(), Blocks.FURNACE.defaultBlockState());
				if (level.getBlockEntity(warm.east(4).below()) instanceof net.minecraft.world.level.block.entity.FurnaceBlockEntity furnace) {
					furnace.setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.RAW_IRON, 8));
				}

				// The loop: copper on the coil's iron, run round to its ring; iron down to a cold junction.
				coil(level, loop.east(4));
				level.setBlockAndUpdate(loop.east(4).above(), COPPER);
				level.setBlockAndUpdate(loop.east(3).above(), COPPER);
				level.setBlockAndUpdate(loop.east(4).below(), IRON);
				level.setBlockAndUpdate(loop.east(4).below(2), IRON);
				level.setBlockAndUpdate(loop.east(4).below(3), COPPER);
			});
			context.waitTicks(10);

			// Kick.
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(kick, Blocks.REDSTONE_BLOCK.defaultBlockState()));
			context.waitTicks(100);
			int steady = signal(server, kick.east(6));
			check(steady == 9, "a coil fed 9 gave its far line " + steady);
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(kick, Blocks.STONE.defaultBlockState()));
			int[] spike = peaks(context, server, kick.east(6), Direction.EAST, 10);
			check(spike[0] == Coils.ceiling(1), "a one-turn coil whose feed was cut kicked its line to " + spike[0] + ", not " + Coils.ceiling(1));
			// The oxidized block beside the ring took the kick's one past 15 as heat.
			int resistorHeat = server.computeOnServer(s -> justfatlard.conductive_copper.Heat.at(s.overworld(), kick.east(2)));
			check(resistorHeat >= justfatlard.conductive_copper.Heat.WARM, "oxidized copper a kick crossed stayed at " + resistorHeat + ", not warmed");
			check(spike[1] == ConductiveCopper.REDSTONE_MAX, "redstone reading the kicked line saw " + spike[1] + ", not " + ConductiveCopper.REDSTONE_MAX);

			// Transformer.
			BlockPos upper = pair.east(6).above(2);
			check(signal(server, upper) == 0, "the upper coil's line was live before anything fed the lower");
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(pair.east(1), Blocks.REDSTONE_BLOCK.defaultBlockState()));
			int on = peak(context, server, upper, 12);
			check(on >= 14, "feeding the lower coil pulsed the upper one's line only to " + on);
			context.waitTicks(60);
			check(signal(server, upper) == 0, "a steady feed crossed the shared iron: " + signal(server, upper));
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(pair.east(1), Blocks.STONE.defaultBlockState()));
			int off = peak(context, server, upper, 12);
			check(off >= 14, "cutting the lower coil's feed pulsed the upper one's line only to " + off);

			server.runOnServer(s -> s.overworld().setBlockAndUpdate(ratio.west(), Blocks.REDSTONE_BLOCK.defaultBlockState()));
			int stepped = peak(context, server, ratio.east(6).above(2), 12);
			check(stepped == 12, "a change of 6 on one turn gave two turns " + stepped + ", not 12");

			// Doubling 15 would be 30, but two turns hold only their own ceiling: more power takes more turns.
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(stepUp.east(1), Blocks.REDSTONE_BLOCK.defaultBlockState()));
			int[] overdriven = peaks(context, server, stepUp.east(6).above(2), Direction.EAST, 12);
			check(overdriven[0] == Coils.ceiling(2), "a change of 15 on one turn gave two turns " + overdriven[0] + ", not " + Coils.ceiling(2));
			check(overdriven[1] == ConductiveCopper.REDSTONE_MAX, "redstone reading a stepped-up line saw " + overdriven[1]);

			// A spike crosses more line than redstone's 15 could: 18 less 16 still reaches the far end.
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(far.east(1), Blocks.REDSTONE_BLOCK.defaultBlockState()));
			int[] reach = peaks(context, server, far.east(11).above(2), Direction.EAST, 12);
			check(reach[1] > 0, "redstone at the end of a line costing 16 from a spike of " + Coils.ceiling(3) + " read nothing: the walk gave up at 15");

			// Induction.
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(warm.east(1), Blocks.REDSTONE_BLOCK.defaultBlockState()));
			context.waitTicks(100);
			int core = heat(server, warm.east(4));
			check(core == justfatlard.conductive_copper.Coils.MAX_WARMTH, "a coil fed 15 kept its iron at " + core + ", not 7");
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				BlockPos snow = warm.east(4).above();
				level.getBlockState(snow).randomTick(level, snow, level.getRandom());
			});
			check(!server.computeOnServer(s -> s.overworld().getBlockState(warm.east(4).above()).is(Blocks.SNOW)), "snow on a live coil's iron did not melt");
			boolean lit = server.computeOnServer(s -> s.overworld().getBlockState(warm.east(4).below()).getValue(net.minecraft.world.level.block.AbstractFurnaceBlock.LIT));
			check(!lit, "a furnace against a live coil lit with no fuel");
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(warm.east(1), Blocks.STONE.defaultBlockState()));
			context.waitTicks(100);
			check(heat(server, warm.east(4)) == 0, "a coil's iron stayed " + heat(server, warm.east(4)) + " warm after its feed was cut");

			// No signal from nothing.
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(loop.east(2).above(), Blocks.REDSTONE_BLOCK.defaultBlockState()));
			context.waitTicks(100);
			int started = heat(server, loop.east(4));
			check(started > 0, "the loop's coil never warmed its iron");
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(loop.east(2).above(), Blocks.AIR.defaultBlockState()));
			context.waitTicks(300);
			int left = signal(server, loop.east(4).above()), still = heat(server, loop.east(4));
			check(left == 0 && still == 0, "a coil fed by its own heat ran on at " + left + ", its iron " + still + " warm");
		}
		context.waitTicks(10);
	}

	/** An iron block with copper on its four sides. */
	private static void coil(ServerLevel level, BlockPos core) {
		level.setBlockAndUpdate(core, IRON);
		for (Direction dir : Direction.Plane.HORIZONTAL) level.setBlockAndUpdate(core.relative(dir), COPPER);
	}

	/** The highest signal read here, tick by tick, over this many ticks. */
	private static int peak(ClientGameTestContext context, TestServerContext server, BlockPos pos, int ticks) {
		int peak = 0;
		for (int i = 0; i < ticks; i++) {
			context.waitTicks(1);
			peak = Math.max(peak, signal(server, pos));
		}
		return peak;
	}

	/** The highest signal the metal carries here, and the highest redstone reads off it across this face, tick by tick. */
	private static int[] peaks(ClientGameTestContext context, TestServerContext server, BlockPos pos, Direction face, int ticks) {
		int[] peak = new int[2];
		for (int i = 0; i < ticks; i++) {
			context.waitTicks(1);
			peak[0] = Math.max(peak[0], signal(server, pos));
			peak[1] = Math.max(peak[1], server.computeOnServer(s -> ConductiveCopper.getSignalThroughCopper(s.overworld(), pos, face)));
		}
		return peak;
	}

	private static int signal(TestServerContext server, BlockPos pos) {
		return server.computeOnServer(s -> ConductiveCopper.signalAt(s.overworld(), pos));
	}

	private static int heat(TestServerContext server, BlockPos pos) {
		return server.computeOnServer(s -> Heat.at(s.overworld(), pos));
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
