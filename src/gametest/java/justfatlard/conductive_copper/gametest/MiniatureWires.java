package justfatlard.conductive_copper.gametest;

import justfatlard.conductive_copper.ConductiveCopper;
import justfatlard.minicraft.Main;
import justfatlard.minicraft.Miniature;
import justfatlard.minicraft.MiniatureBlockEntity;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * Insulated wires built as Minicraft miniatures: a copper core wrapped in wool, carrying a signal
 * from the copper at one pin to the copper at another and nowhere else. A straight wire, an elbow,
 * an elbow up, a T, a cross, and a crossover whose two lines pass without meeting; an iron core is
 * a resistor; a lightning rod in a core is a diode, passing a signal only from its base to its tip;
 * an iron chain in a core is a fuse, which lightning blows, leaving the part open;
 * a miniature of wool alone carries nothing; one giving power of its own powers the copper beside
 * it; and a wire broken goes dark.
 *
 * <p>Full level only.
 */
public final class MiniatureWires implements FabricClientGameTest {

	private static final int N = 6;
	private static final int MID = 2;
	private static final int SETTLE = 10;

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
				for (int x = -2; x <= 12; x++) for (int z = -4; z <= 56; z++) for (int y = -1; y <= 4; y++) {
					level.setBlockAndUpdate(origin.offset(x, y, z), (y == -1 ? Blocks.STONE : Blocks.AIR).defaultBlockState());
				}
			});
			context.waitTicks(SETTLE);

			// Each wire at x 2, fed from the west: redstone block, copper, the wire.
			BlockPos straight = origin.offset(2, 0, 0), elbow = origin.offset(2, 0, 5), up = origin.offset(2, 0, 10),
				tee = origin.offset(2, 0, 15), cross = origin.offset(2, 0, 20), over = origin.offset(2, 0, 25),
				resistor = origin.offset(2, 0, 30), bare = origin.offset(2, 0, 35);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				place(level, straight, wire(Blocks.COPPER_BLOCK.waxed().unaffected().defaultBlockState(), Direction.WEST, Direction.EAST));
				place(level, elbow, wire(copper(), Direction.WEST, Direction.NORTH));
				place(level, up, wire(copper(), Direction.WEST, Direction.UP));
				place(level, tee, wire(copper(), Direction.WEST, Direction.EAST, Direction.NORTH));
				place(level, cross, wire(copper(), Direction.WEST, Direction.EAST, Direction.NORTH, Direction.SOUTH));
				place(level, over, crossover());
				place(level, resistor, wire(Blocks.IRON_BARS.defaultBlockState(), Direction.WEST, Direction.EAST));
				place(level, bare, wire(null));
				for (BlockPos wire : List.of(straight, elbow, up, tee, cross, over, resistor, bare)) {
					for (Direction dir : Direction.values()) {
						if (dir == Direction.DOWN) continue;
						level.setBlockAndUpdate(wire.relative(dir), copper());
						if (dir != Direction.WEST) level.setBlockAndUpdate(wire.relative(dir, 2), Blocks.REDSTONE_LAMP.defaultBlockState());
					}
				}
				// Fed last, so the walk meets every wire whole.
				for (BlockPos wire : List.of(straight, elbow, up, tee, cross, over, resistor, bare)) {
					level.setBlockAndUpdate(wire.west(2), Blocks.REDSTONE_BLOCK.defaultBlockState());
				}
			});
			context.waitTicks(SETTLE);

			check(lit(server, straight.east(2)), "a straight wire carried nothing west to east");
			check(!lit(server, straight.north(2)) && !lit(server, straight.above(2)), "a straight wire leaked out of its sides");
			check(lit(server, elbow.north(2)) && !lit(server, elbow.east(2)), "an elbow from west to north was not one");
			check(lit(server, up.above(2)) && !lit(server, up.east(2)), "an elbow from west up was not one");
			check(lit(server, tee.east(2)) && lit(server, tee.north(2)) && !lit(server, tee.south(2)), "a T did not split west to east and north alone");
			check(lit(server, cross.east(2)) && lit(server, cross.north(2)) && lit(server, cross.south(2)) && !lit(server, cross.above(2)), "a cross did not split four ways flat");
			check(lit(server, over.east(2)), "the west-east line of a crossover carried nothing");
			check(!lit(server, over.south(2)) && !lit(server, over.north(2)), "a crossover joined its two lines");
			check(!lit(server, bare.east(2)), "a miniature of wool alone carried a signal");

			int copperWire = signal(server, straight.east()), ironWire = signal(server, resistor.east());
			check(ironWire == copperWire - ConductiveCopper.IRON, "past an iron-cored wire the signal was " + ironWire + ", not " + (copperWire - ConductiveCopper.IRON));

			// The crossover's other line, fed from the north, reaches the south and still not the east.
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(over.west(2), Blocks.STONE.defaultBlockState());
				level.setBlockAndUpdate(over.north(2), Blocks.REDSTONE_BLOCK.defaultBlockState());
			});
			context.waitTicks(SETTLE);
			check(lit(server, over.south(2)), "the north-south line of a crossover carried nothing");
			check(!lit(server, over.east(2)), "a crossover fed from the north lit its west-east line");

			// A rod cell pointing east in a west-east core: fed from the west it passes, from the east not.
			BlockPos forward = origin.offset(2, 0, 41), backward = origin.offset(2, 0, 46);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (BlockPos wire : List.of(forward, backward)) {
					place(level, wire, diode());
					level.setBlockAndUpdate(wire.west(), copper());
					level.setBlockAndUpdate(wire.east(), copper());
				}
				level.setBlockAndUpdate(forward.east(2), Blocks.REDSTONE_LAMP.defaultBlockState());
				level.setBlockAndUpdate(backward.west(2), Blocks.REDSTONE_LAMP.defaultBlockState());
				level.setBlockAndUpdate(forward.west(2), Blocks.REDSTONE_BLOCK.defaultBlockState());
				level.setBlockAndUpdate(backward.east(2), Blocks.REDSTONE_BLOCK.defaultBlockState());
			});
			context.waitTicks(SETTLE);
			int passed = signal(server, forward.east()), back = signal(server, backward.west());
			check(passed > 0 && lit(server, forward.east(2)), "a diode fed at its base did not pass the signal to its tip: " + passed);
			check(back == 0 && !lit(server, backward.west(2)), "a diode fed at its tip let the signal back to its base: " + back);

			// What Block Tip says of each part.
			String[] labels = server.computeOnServer(s -> {
				ServerLevel level = s.overworld();
				return new String[] {
					describe(level, forward), describe(level, resistor), describe(level, straight), describe(level, over), describe(level, bare)};
			});
			check("One way, west to east".equals(labels[0]), "a diode reads \"" + labels[0] + "\"");
			check(("Resistance " + ConductiveCopper.IRON).equals(labels[1]), "an iron-cored wire reads \"" + labels[1] + "\"");
			check("Lossless".equals(labels[2]), "a copper wire reads \"" + labels[2] + "\"");
			check("2 separate lines".equals(labels[3]), "a crossover reads \"" + labels[3] + "\"");
			check(labels[4] == null, "a miniature of wool reads \"" + labels[4] + "\"");

			// A fuse: an iron chain cell in a copper core, on a line with a lightning rod and no ground.
			BlockPos fuse = origin.offset(2, 0, 52);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				place(level, fuse, withCell(Blocks.IRON_CHAIN.defaultBlockState().setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS, Direction.Axis.X)));
				level.setBlockAndUpdate(fuse.west(), copper());
				level.setBlockAndUpdate(fuse.west().above(), Blocks.LIGHTNING_ROD.waxed().unaffected().defaultBlockState());
				level.setBlockAndUpdate(fuse.east(), copper());
				level.setBlockAndUpdate(fuse.east(2), Blocks.REDSTONE_LAMP.defaultBlockState());
				level.setBlockAndUpdate(fuse.west(2), Blocks.REDSTONE_BLOCK.defaultBlockState());
			});
			context.waitTicks(SETTLE);
			check(lit(server, fuse.east(2)), "a whole fuse did not carry the signal");
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				BlockState rod = level.getBlockState(fuse.west().above());
				((net.minecraft.world.level.block.LightningRodBlock) rod.getBlock()).onLightningStrike(rod, level, fuse.west().above());
			});
			context.waitTicks(SETTLE + 2);
			int chains = server.computeOnServer(s -> {
				justfatlard.minicraft.api.MinicraftApi.Cells cells = justfatlard.minicraft.api.MinicraftApi.cells(s.overworld(), fuse).orElseThrow();
				int count = 0;
				for (int x = 0; x < N; x++) for (int y = 0; y < N; y++) for (int z = 0; z < N; z++) if (cells.at(x, y, z).is(Blocks.IRON_CHAIN)) count++;
				return count;
			});
			check(chains == 0, "lightning left " + chains + " chain cells in the fuse");
			check(!lit(server, fuse.east(2)), "a blown fuse still carried the signal");

			// A miniature giving power of its own, its handle on, powers the copper beside it.
			BlockPos handled = origin.offset(8, 0, 0);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				place(level, handled, wire(null));
				level.setBlockAndUpdate(handled.east(), copper());
				level.setBlockAndUpdate(handled.east(2), Blocks.REDSTONE_LAMP.defaultBlockState());
			});
			context.waitTicks(SETTLE);
			check(!lit(server, handled.east(2)), "copper beside a miniature giving nothing was lit");
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(handled, level.getBlockState(handled).setValue(justfatlard.minicraft.MiniatureBlock.HANDLED, true));
			});
			context.waitTicks(SETTLE);
			check(lit(server, handled.east(2)), "copper beside a miniature with its handle on was not powered by it");

			// Heat crosses a copper core as one more block of copper, and nothing crosses wool or coal.
			BlockPos hot = origin.offset(8, 0, 4), woolPart = origin.offset(8, 0, 8), coalPart = origin.offset(8, 0, 12);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				place(level, hot, wire(copper(), Direction.WEST, Direction.EAST));
				place(level, woolPart, wire(null));
				place(level, coalPart, withCell(Blocks.COAL_BLOCK.defaultBlockState()));
				for (BlockPos part : List.of(hot, woolPart, coalPart)) {
					level.setBlockAndUpdate(part.west(2), Blocks.MAGMA_BLOCK.defaultBlockState());
					level.setBlockAndUpdate(part.west(), copper());
					level.setBlockAndUpdate(part.east(), copper());
				}
			});
			context.waitTicks(2);
			int[] heat = server.computeOnServer(s -> new int[] {
				justfatlard.conductive_copper.Heat.at(s.overworld(), hot.east()),
				justfatlard.conductive_copper.Heat.at(s.overworld(), woolPart.east()),
				justfatlard.conductive_copper.Heat.at(s.overworld(), coalPart.east())});
			// Magma is 10: the copper beside it holds 10, the core loses 1 leaving it, the far copper 1 more.
			check(heat[0] == 8, "copper past a wire part is " + heat[0] + " warm, not 8");
			check(heat[1] == 0, "copper past a wool part is " + heat[1] + " warm, not 0");
			check(heat[2] == 0, "copper past a coal core is " + heat[2] + " warm, not 0");

			// A wire broken: the lamp past it goes dark.
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(straight, Blocks.AIR.defaultBlockState()));
			context.waitTicks(SETTLE);
			check(!lit(server, straight.east(2)), "a lamp past a broken wire stayed lit");
		}
		context.waitTicks(10);
	}

	private static BlockState copper() {
		return Blocks.COPPER_BLOCK.waxed().unaffected().defaultBlockState();
	}

	/**
	 * Wool through and through, with a core of {@code core} from the middle out to each of these
	 * faces, ending on it: the pins. Null for no core.
	 */
	private static ItemStack wire(BlockState core, Direction... pins) {
		byte[] cells = new byte[N * N * N];
		java.util.Arrays.fill(cells, (byte) 1);
		for (Direction pin : pins) {
			for (int step = 0; step < N; step++) {
				int x = MID + pin.getStepX() * step, y = MID + pin.getStepY() * step, z = MID + pin.getStepZ() * step;
				if (x < 0 || y < 0 || z < 0 || x >= N || y >= N || z >= N) break;
				cells[(y * N + z) * N + x] = 2;
			}
		}
		BlockState fill = core == null ? Blocks.WOOL.white().defaultBlockState() : core;
		return new Miniature(N, List.of(Blocks.WOOL.white().defaultBlockState(), fill), cells).toItem();
	}

	/** A copper core west to east, wool around it, with this cell in the middle. */
	private static ItemStack withCell(BlockState middle) {
		byte[] cells = new byte[N * N * N];
		java.util.Arrays.fill(cells, (byte) 1);
		for (int x = 0; x < N; x++) cells[(MID * N + MID) * N + x] = 2;
		cells[(MID * N + MID) * N + MID] = 3;
		return new Miniature(N, List.of(Blocks.WOOL.white().defaultBlockState(), copper(), middle), cells).toItem();
	}

	/** A copper core west to east, wool around it, with a lightning rod cell in the middle pointing east. */
	private static ItemStack diode() {
		byte[] cells = new byte[N * N * N];
		java.util.Arrays.fill(cells, (byte) 1);
		for (int x = 0; x < N; x++) cells[(MID * N + MID) * N + x] = 2;
		cells[(MID * N + MID) * N + MID] = 3;
		BlockState rod = Blocks.LIGHTNING_ROD.waxed().unaffected().defaultBlockState()
			.setValue(net.minecraft.world.level.block.DirectionalBlock.FACING, Direction.EAST);
		return new Miniature(N, List.of(Blocks.WOOL.white().defaultBlockState(), copper(), rod), cells).toItem();
	}

	/** West to east along row 1, north to south along row 4, wool between: two lines passing. */
	private static ItemStack crossover() {
		byte[] cells = new byte[N * N * N];
		java.util.Arrays.fill(cells, (byte) 1);
		for (int i = 0; i < N; i++) {
			cells[(1 * N + MID) * N + i] = 2;
			cells[(4 * N + i) * N + MID] = 2;
		}
		return new Miniature(N, List.of(Blocks.WOOL.white().defaultBlockState(), copper()), cells).toItem();
	}

	private static void place(ServerLevel level, BlockPos pos, ItemStack miniature) {
		level.setBlockAndUpdate(pos, Main.MINIATURE.defaultBlockState());
		if (level.getBlockEntity(pos) instanceof MiniatureBlockEntity entity) entity.applyComponentsFromItemStack(miniature);
	}

	private static boolean lit(TestServerContext server, BlockPos lamp) {
		return server.computeOnServer(s -> s.overworld().getBlockState(lamp).getValue(RedstoneLampBlock.LIT));
	}

	private static int signal(TestServerContext server, BlockPos pos) {
		return server.computeOnServer(s -> ConductiveCopper.signalAt(s.overworld(), pos));
	}

	private static String describe(ServerLevel level, BlockPos pos) {
		return justfatlard.conductive_copper.integration.Miniatures.describe(level, pos, level.getBlockState(pos));
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
