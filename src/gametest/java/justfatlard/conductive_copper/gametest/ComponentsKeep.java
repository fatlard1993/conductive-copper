package justfatlard.conductive_copper.gametest;

import justfatlard.conductive_copper.Capacitors;
import justfatlard.conductive_copper.Cells;
import justfatlard.conductive_copper.Coils;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.Direction;

/**
 * What built components keep: a capacitor's charge and a galvanic cell both outlast a save and
 * reload, the cell found again when its chunk loads; an empty capacitor and a coil are found again
 * too, though neither has a charge to keep; and a capacitor out in the rain leaks faster than its
 * twin under a roof.
 *
 * <p>Full level only.
 */
public final class ComponentsKeep implements FabricClientGameTest {

	private static final int SETTLE = 8;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equals(System.getProperty("pandorical.test.level", "smoke"))) return;

		BlockState copper = Blocks.COPPER_BLOCK.waxed().unaffected().defaultBlockState();
		BlockState wool = Blocks.WOOL.white().defaultBlockState();
		BlockPos origin, cap, water, empty, coil;
		int charged;
		TestWorldSave save;

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			save = world.getWorldSave();
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			BlockPos spawn = server.computeOnServer(s -> connection.getServerPlayer().blockPosition());
			origin = new BlockPos(spawn.getX() - 8, 200, spawn.getZ() - 8);
			cap = origin;
			water = origin.south(5).east(2);
			empty = origin.east(8);
			coil = origin.east(8).south(5);
			BlockPos o = origin;

			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (int x = -2; x <= 16; x++) for (int z = -2; z <= 16; z++) for (int y = -1; y <= 4; y++) {
					level.setBlockAndUpdate(o.offset(x, y, z), (y == -1 ? Blocks.STONE : Blocks.AIR).defaultBlockState());
				}
			});
			context.waitTicks(SETTLE);

			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				capacitor(level, cap, copper, wool);
				level.setBlockAndUpdate(cap, Blocks.REDSTONE_BLOCK.defaultBlockState());
				level.setBlockAndUpdate(water.north(), Blocks.POTENT_SULFUR.defaultBlockState());
				level.setBlockAndUpdate(water.west(), Blocks.GLASS.defaultBlockState());
				level.setBlockAndUpdate(water.east(), Blocks.IRON_CHAIN.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
				// Two chains: the cell eats one now and then, and the check after loading needs one left.
				level.setBlockAndUpdate(water.above(), Blocks.IRON_CHAIN.defaultBlockState());
				level.setBlockAndUpdate(water.south(), copper);
				// Walled in: if the cell eats its chain while the capacitor charges, its water would run to the
				// plates, five blocks off, and ground them, emptying the charge once a second.
				for (BlockPos wall : new BlockPos[] {water.east(2), water.east().north(), water.east().south()}) level.setBlockAndUpdate(wall, Blocks.GLASS.defaultBlockState());
				level.setBlockAndUpdate(water, Blocks.WATER.defaultBlockState());
				capacitor(level, empty, copper, wool);
				level.setBlockAndUpdate(coil, Blocks.IRON_BLOCK.defaultBlockState());
				for (Direction side : Direction.Plane.HORIZONTAL) level.setBlockAndUpdate(coil.relative(side), copper);
			});
			// Wait on the charge itself, not a set number of ticks: it should be most of the way in 80.
			int waited = 0;
			while (waited < 400 && server.computeOnServer(s -> Capacitors.at(s.overworld(), cap.east(3))) < 13) {
				context.waitTicks(10);
				waited += 10;
			}
			String state = server.computeOnServer(s -> {
				ServerLevel level = s.overworld();
				Capacitors.Capacitor found = Capacitors.of(level, cap.east(3));
				return (found == null ? "no capacitor found" : "capacity " + found.capacity() + ", charge " + found.level())
					+ ", feed " + justfatlard.conductive_copper.ConductiveCopper.signalAt(level, cap.east(1))
					+ (level.isRaining() ? ", raining" : "") + (level.isThundering() ? ", thundering" : "");
			});
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(cap, Blocks.STONE.defaultBlockState()));
			context.waitTicks(4);
			charged = server.computeOnServer(s -> Capacitors.at(s.overworld(), cap.east(3)));
			check(charged >= 10, "the capacitor charged only to " + charged + " before the save, after " + waited + " ticks fed: " + state);
		}

		try (TestSingleplayerContext world = save.open()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			context.waitTicks(30);
			int kept = server.computeOnServer(s -> Capacitors.at(s.overworld(), cap.east(3)));
			check(kept >= charged - 2 && kept > 0, "the capacitor held " + charged + " when saved and " + kept + " after loading");
			int cell = server.computeOnServer(s -> Cells.at(s.overworld(), water.south()));
			check(cell == Cells.STRENGTH, "the galvanic cell was not found again after loading: its copper reads " + cell);
			boolean emptyFound = server.computeOnServer(s -> Capacitors.of(s.overworld(), empty.east(3)) != null);
			check(emptyFound, "an empty capacitor was not found again after loading");
			boolean coilFound = server.computeOnServer(s -> Coils.of(s.overworld(), coil.north()) != null);
			check(coilFound, "a coil was not found again after loading");

			// Twin capacitors in the rain, one under a roof: the one out in it leaks faster.
			BlockPos open = origin.south(10), roofed = origin.south(13);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (BlockPos lane : new BlockPos[] {open, roofed}) {
					capacitor(level, lane, copper, wool);
					level.setBlockAndUpdate(lane, Blocks.REDSTONE_BLOCK.defaultBlockState());
				}
				for (int x = 0; x <= 4; x++) level.setBlockAndUpdate(roofed.east(x).above(3), Blocks.STONE.defaultBlockState());
			});
			context.waitTicks(100);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(open, Blocks.STONE.defaultBlockState());
				level.setBlockAndUpdate(roofed, Blocks.STONE.defaultBlockState());
				s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withSuppressedOutput(), "weather rain");
			});
			context.waitTicks(120);
			int wet = server.computeOnServer(s -> Capacitors.at(s.overworld(), open.east(3)));
			int dry = server.computeOnServer(s -> Capacitors.at(s.overworld(), roofed.east(3)));
			server.runOnServer(s -> s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withSuppressedOutput(), "weather clear"));
			check(wet < dry, "a capacitor out in the rain held " + wet + " and its twin under a roof " + dry + ": rain did not speed its leak");
		}
		context.waitTicks(10);
	}

	/** Plates two high at east 1 and 3, wool between, fed from the block at {@code lane}. */
	private static void capacitor(ServerLevel level, BlockPos lane, BlockState copper, BlockState wool) {
		for (int y = 0; y <= 1; y++) {
			level.setBlockAndUpdate(lane.east(1).above(y), copper);
			level.setBlockAndUpdate(lane.east(2).above(y), wool);
			level.setBlockAndUpdate(lane.east(3).above(y), copper);
		}
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
