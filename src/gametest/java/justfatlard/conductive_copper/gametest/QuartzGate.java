package justfatlard.conductive_copper.gametest;

import justfatlard.conductive_copper.Capacitors;
import justfatlard.conductive_copper.ConductiveCopper;
import justfatlard.conductive_copper.QuartzGates;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A quartz pillar in a copper line is a gate: the signal on its sides decides how much of the
 * line's passes, main times side over fifteen, both ways.
 *
 * <ul>
 * <li>Switch: a redstone block at its side passes the line whole; taken away, nothing passes.
 * <li>Dimmer: a weaker copper line at its side passes the main line at that strength, and Block
 * Tip shows the side's strength.
 * <li>Scaling: a weak main line and a weak side pass their product over fifteen, less than either.
 * <li>Sample and hold: a capacitor charged through the gate keeps its line live after the gate is
 * shut and its feed gone, with nothing going back out; opened again, the charge flows back
 * through the gate the other way.
 * </ul>
 *
 * <p>Full level only.
 */
public final class QuartzGate implements FabricClientGameTest {
	private static final BlockState COPPER = Blocks.COPPER_BLOCK.waxed().unaffected().defaultBlockState();
	private static final BlockState EXPOSED = Blocks.COPPER_BLOCK.waxed().exposed().defaultBlockState();
	private static final BlockState GATE = Blocks.QUARTZ_PILLAR.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X);

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equals(System.getProperty("pandorical.test.level", "smoke"))) return;

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			BlockPos spawn = server.computeOnServer(s -> connection.getServerPlayer().blockPosition());
			// Each lane: the feed at x, copper at x+1, the gate at x+2, copper at x+3 and x+4.
			BlockPos sw = new BlockPos(spawn.getX() - 6, 200, spawn.getZ() - 6), dim = sw.south(8), hold = sw.south(14);

			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withSuppressedOutput(), "weather clear");
				for (int x = -1; x <= 8; x++) for (int z = -2; z <= 23; z++) for (int y = -1; y <= 2; y++) {
					level.setBlockAndUpdate(sw.offset(x, y, z), (y == -1 ? Blocks.STONE : Blocks.AIR).defaultBlockState());
				}
				for (BlockPos lane : new BlockPos[] {sw, dim, hold}) {
					level.setBlockAndUpdate(lane.east(1), COPPER);
					level.setBlockAndUpdate(lane.east(2), GATE);
					level.setBlockAndUpdate(lane.east(3), COPPER);
				}
				level.setBlockAndUpdate(sw.east(4), COPPER);
				// The dimmer's side: a run of exposed copper north from the gate, fed at its far end.
				for (int z = 1; z <= 4; z++) level.setBlockAndUpdate(dim.east(2).north(z), EXPOSED);
				level.setBlockAndUpdate(dim.east(4), COPPER);
				// Sample and hold: the gate's far copper is a capacitor's plate.
				level.setBlockAndUpdate(hold.east(4), Blocks.GLASS.defaultBlockState());
				level.setBlockAndUpdate(hold.east(5), COPPER);
				level.setBlockAndUpdate(hold.east(6), COPPER);
				for (BlockPos lane : new BlockPos[] {sw, dim, hold}) level.setBlockAndUpdate(lane, Blocks.REDSTONE_BLOCK.defaultBlockState());
			});
			context.waitTicks(10);

			// Switch.
			check(signal(server, sw.east(1)) == 15, "the switch lane's feed reads " + signal(server, sw.east(1)));
			check(signal(server, sw.east(4)) == 0, "a quartz gate with nothing at its side passed " + signal(server, sw.east(4)));
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(sw.east(2).north(), Blocks.REDSTONE_BLOCK.defaultBlockState()));
			context.waitTicks(10);
			check(signal(server, sw.east(4)) == 15, "a quartz gate with a redstone block at its side passed " + signal(server, sw.east(4)) + ", not 15");
			check("Gate, control 15/15".equals(label(server, sw.east(2))), "Block Tip reads \"" + label(server, sw.east(2)) + "\" for an open gate");
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(sw.east(2).north(), Blocks.AIR.defaultBlockState()));
			context.waitTicks(10);
			check(signal(server, sw.east(4)) == 0, "a quartz gate whose side went dark still passed " + signal(server, sw.east(4)));

			// Dimmer.
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(dim.east(2).north(5), Blocks.REDSTONE_BLOCK.defaultBlockState()));
			context.waitTicks(10);
			int side = signal(server, dim.east(2).north());
			check(side > 0 && side < 15, "the dimmer's side line reads " + side + ": the lane is wrong");
			check(signal(server, dim.east(4)) == side, "a quartz gate with " + side + " at its side passed " + signal(server, dim.east(4)) + " of 15");
			check(("Gate, control " + side + "/15").equals(label(server, dim.east(2))), "Block Tip reads \"" + label(server, dim.east(2)) + "\" for a gate at " + side);

			// Scaling: main and side each fed down exposed copper, so both are weak and differ.
			BlockPos scale = sw.south(18).west(1), scaleGate = scale.east(5);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(scale, Blocks.REDSTONE_BLOCK.defaultBlockState());
				for (int x = 1; x <= 4; x++) level.setBlockAndUpdate(scale.east(x), EXPOSED);
				level.setBlockAndUpdate(scaleGate, GATE);
				level.setBlockAndUpdate(scaleGate.east(), COPPER);
				level.setBlockAndUpdate(scaleGate.east(2), COPPER);
				for (int z = 1; z <= 4; z++) level.setBlockAndUpdate(scaleGate.south(z), EXPOSED);
				level.setBlockAndUpdate(scaleGate.south(5), Blocks.REDSTONE_BLOCK.defaultBlockState());
			});
			context.waitTicks(10);
			int main = signal(server, scaleGate.west()), control = signal(server, scaleGate.south());
			check(main < 15 && control < 15 && main * control / 15 < Math.min(main, control), "the scaling lane reads main " + main + " and side " + control + ": the lane is wrong");
			int scaled = signal(server, scaleGate.east(2));
			check(scaled == main * control / 15, "a quartz gate with " + main + " on its line and " + control + " at its side passed " + scaled + ", not " + main * control / 15);

			// Sample and hold.
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(hold.east(2).north(), Blocks.REDSTONE_BLOCK.defaultBlockState()));
			context.waitTicks(100);
			int charged = server.computeOnServer(s -> Capacitors.at(s.overworld(), hold.east(5)));
			check(charged >= 12, "a capacitor fed through an open gate charged only to " + charged);
			server.runOnServer(s -> {
				s.overworld().setBlockAndUpdate(hold.east(2).north(), Blocks.AIR.defaultBlockState());
			});
			context.waitTicks(4);
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(hold, Blocks.STONE.defaultBlockState()));
			context.waitTicks(60);
			int held = signal(server, hold.east(6));
			check(held >= 10, "a capacitor behind a shut gate kept its line only at " + held);
			check(signal(server, hold.east(1)) == 0, "a shut gate let the capacitor's charge back out: " + signal(server, hold.east(1)));
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(hold.east(2).north(), Blocks.REDSTONE_BLOCK.defaultBlockState()));
			context.waitTicks(10);
			int back = signal(server, hold.east(1));
			check(back >= 8, "an open gate passed the capacitor's charge back the other way only at " + back);
		}
		context.waitTicks(10);
	}

	private static String label(TestServerContext server, BlockPos pos) {
		return server.computeOnServer(s -> QuartzGates.describe(s.overworld(), pos, s.overworld().getBlockState(pos)));
	}

	private static int signal(TestServerContext server, BlockPos pos) {
		return server.computeOnServer(s -> ConductiveCopper.signalAt(s.overworld(), pos));
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
