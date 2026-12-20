package justfatlard.conductive_copper.gametest;

import justfatlard.conductive_copper.Cells;
import justfatlard.conductive_copper.ConductiveCopper;
import justfatlard.conductive_copper.integration.Miniatures;
import justfatlard.minicraft.Main;
import justfatlard.minicraft.MiniatureBlockEntity;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/**
 * A capacitor, a coil, coupled coils, a galvanic cell and a quartz gate built inside miniatures,
 * crafted from their recipes. All but the cell are fed at their west pin from a redstone block
 * through copper and read at their east pin; the cell, unfed, is read at its west pin.
 *
 * <ul>
 * <li>Capacitor: the east line is dead until the charge builds, then live; Block Tip shows the
 * charge; with the feed cut the east line stays live on the charge.
 * <li>Coil: the east line builds up rather than at once, holds a moment when the feed is cut, and
 * kicks one past redstone, to 16; then dies.
 * <li>Coupled coils: feeding the lower coil pulses the upper coil's line, a steady feed leaves it
 * dark, cutting the feed pulses it again.
 * <li>Galvanic cell: unfed, it gives its line the cell's steady signal; each chain cell it eats
 * leaves one fewer on Block Tip, and with the last gone its line dies.
 * <li>Quartz gate: fed at its west pin, it passes nothing east until its north pin, its control,
 * is fed, then all of it, and Block Tip shows the control.
 * </ul>
 *
 * <p>Full level only.
 */
public final class MiniatureDevices implements FabricClientGameTest {
	private static final BlockState COPPER = Blocks.COPPER_BLOCK.waxed().unaffected().defaultBlockState();

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equals(System.getProperty("pandorical.test.level", "smoke"))) return;

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			BlockPos spawn = server.computeOnServer(s -> connection.getServerPlayer().blockPosition());
			BlockPos origin = new BlockPos(spawn.getX() - 10, 200, spawn.getZ() - 10);
			BlockPos cap = origin, coil = origin.south(4), pair = origin.south(8), cell = origin.south(12), gate = origin.south(17);
			ItemLike w = Blocks.WOOL.white(), c = Items.COPPER_INGOT;

			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (int x = -1; x <= 6; x++) for (int z = -2; z <= 19; z++) for (int y = -1; y <= 2; y++) {
					level.setBlockAndUpdate(origin.offset(x, y, z), (y == -1 ? Blocks.STONE : Blocks.AIR).defaultBlockState());
				}
				lane(level, cap, craft(s, level, 2, List.of(w, c, c, Blocks.GLASS)));
				lane(level, coil, craft(s, level, 3, List.of(w, c, Items.IRON_INGOT)));
				lane(level, pair, craft(s, level, 2, List.of(w, c, c, Items.IRON_INGOT)));
				lane(level, cell, craft(s, level, 3, List.of(w, c, Blocks.IRON_CHAIN, Blocks.POTENT_SULFUR, Items.WATER_BUCKET, Items.AIR)));
				lane(level, gate, craft(s, level, 3, List.of(w, c, Blocks.QUARTZ_PILLAR)));
				// The gate's control: copper at its north pin, fed later from beyond.
				level.setBlockAndUpdate(gate.east(2).north(), COPPER);
				level.setBlockAndUpdate(gate, Blocks.REDSTONE_BLOCK.defaultBlockState());
			});
			context.waitTicks(10);
			check(signal(server, cap.east(3)) == 0, "a capacitor part's far line was live before it was fed");

			// Capacitor.
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(cap, Blocks.REDSTONE_BLOCK.defaultBlockState()));
			context.waitTicks(200);
			int charged = signal(server, cap.east(3));
			check(charged >= 12, "a capacitor part fed 15 for ten seconds gave its far line " + charged);
			String label = server.computeOnServer(s -> Miniatures.describe(s.overworld(), cap.east(2), s.overworld().getBlockState(cap.east(2))));
			check(label.equals("Capacitor " + charged + "/15, holds 4"), "Block Tip read \"" + label + "\" for a capacitor part charged " + charged);
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(cap, Blocks.STONE.defaultBlockState()));
			context.waitTicks(60);
			int held = signal(server, cap.east(3));
			check(held >= 10, "a capacitor part's far line fell to " + held + " three seconds after its feed was cut");
			// A comparator reads the charge, as one behind a full-size plate does: against the part itself,
			// or behind the copper at its pin, reading through it to the part as through a block to a chest.
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				// Placed as a player places one, which is what has it take its first reading.
				for (Object[] at : new Object[][] {{cap.east(4), net.minecraft.core.Direction.WEST}, {cap.east(2).south(), net.minecraft.core.Direction.NORTH}}) {
					BlockPos spot = (BlockPos) at[0];
					BlockState comparator = Blocks.COMPARATOR.defaultBlockState()
						.setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, (net.minecraft.core.Direction) at[1]);
					level.setBlockAndUpdate(spot, comparator);
					comparator.getBlock().setPlacedBy(level, spot, comparator, null, net.minecraft.world.item.ItemStack.EMPTY);
				}
			});
			context.waitTicks(4);
			int[] compared = server.computeOnServer(s -> new int[] {
				((net.minecraft.world.level.block.entity.ComparatorBlockEntity) s.overworld().getBlockEntity(cap.east(4))).getOutputSignal(),
				((net.minecraft.world.level.block.entity.ComparatorBlockEntity) s.overworld().getBlockEntity(cap.east(2).south())).getOutputSignal(),
				justfatlard.conductive_copper.ConductiveCopper.signalAt(s.overworld(), cap.east(3))});
			check(compared[0] > 0 && Math.abs(compared[0] - compared[2]) <= 1, "a comparator behind a capacitor part's pin holding " + compared[2] + " read " + compared[0]);
			check(compared[1] > 0 && Math.abs(compared[1] - compared[2]) <= 1, "a comparator against a capacitor part holding " + compared[2] + " read " + compared[1]);
			server.runOnServer(s -> {
				s.overworld().setBlockAndUpdate(cap.east(4), Blocks.AIR.defaultBlockState());
				s.overworld().setBlockAndUpdate(cap.east(2).south(), Blocks.AIR.defaultBlockState());
			});

			// Coil.
			// A lamp at the end of the line, so the kick's one past 15 is handed past the metal and spent as heat.
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(coil.east(4), Blocks.REDSTONE_LAMP.defaultBlockState()));
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(coil, Blocks.REDSTONE_BLOCK.defaultBlockState()));
			context.waitTicks(4);
			int early = signal(server, coil.east(3));
			check(early < 15, "a coil part carried the full signal at once");
			context.waitTicks(80);
			check(signal(server, coil.east(3)) >= 14, "a coil part fed for four seconds carried only " + signal(server, coil.east(3)));
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(coil, Blocks.STONE.defaultBlockState()));
			int kick = peak(context, server, coil.east(3), 6);
			check(kick == justfatlard.conductive_copper.Coils.ceiling(1), "a one-turn coil part whose feed was cut kicked its line to " + kick + ", not " + justfatlard.conductive_copper.Coils.ceiling(1));
			int warmth = server.computeOnServer(s -> justfatlard.conductive_copper.Heat.at(s.overworld(), coil.east(3)));
			check(warmth >= justfatlard.conductive_copper.Heat.WARM, "copper handing a coil part's kick of 16 to a lamp stayed at " + warmth + ", not warmed");
			context.waitTicks(80);
			check(signal(server, coil.east(3)) == 0, "a coil part's line was still live four seconds after its feed was cut");

			// Coupled coils.
			check(signal(server, pair.east(3)) == 0, "the upper coil's line was live before anything fed the lower");
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(pair, Blocks.REDSTONE_BLOCK.defaultBlockState()));
			int on = peak(context, server, pair.east(3), 12);
			check(on >= 14, "feeding the lower coil pulsed the upper one's line only to " + on);
			context.waitTicks(60);
			check(signal(server, pair.east(3)) == 0, "a steady feed crossed between coupled coils: " + signal(server, pair.east(3)));
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(pair, Blocks.STONE.defaultBlockState()));
			int off = peak(context, server, pair.east(3), 12);
			check(off >= 14, "cutting the lower coil's feed pulsed the upper one's line only to " + off);

			// Galvanic cell: its pin is west, so the copper there is its line, fed by nothing else.
			int steady = signal(server, cell.east(1));
			check(steady >= Cells.STRENGTH - 1 && steady <= Cells.STRENGTH, "a cell part gave its line " + steady + ", not the cell's " + Cells.STRENGTH);
			check(signal(server, cell.east(3)) == 0, "a cell part fed the copper on its side with no pin: " + signal(server, cell.east(3)));
			// The part also eats on its own, at random, so each step reads what is left before eating.
			int left = chains(label(server, cell.east(2)));
			check(left >= 1 && left <= 3, "a fresh cell part reads \"" + label(server, cell.east(2)) + "\", not one to three chains left");
			while (left > 0) {
				boolean ate = server.computeOnServer(s -> Miniatures.eat(s.overworld(), cell.east(2)));
				context.waitTicks(10);
				String read = label(server, cell.east(2));
				int now = signal(server, cell.east(1)), after = chains(read);
				check(ate && after < left, "a cell part with " + left + " chain cells that ate one reads \"" + read + "\"");
				if (after > 0) check(now == steady, "a cell part with " + after + " chain cells left gave its line " + now + ", not " + steady);
				else {
					check(read != null && !read.startsWith("Cell"), "a cell part with its last chain eaten still reads \"" + read + "\"");
					check(now == 0, "a cell part with no iron left still gave its line " + now);
				}
				left = after;
			}
			check(!server.computeOnServer(s -> Miniatures.eat(s.overworld(), cell.east(2))), "a spent cell part ate another chain cell");

			// Quartz gate: fed all along at its west pin.
			check(signal(server, gate.east(1)) == 15, "the gate lane's feed reads " + signal(server, gate.east(1)));
			check(signal(server, gate.east(3)) == 0, "a gate part with its control dark passed " + signal(server, gate.east(3)));
			check("Gate, control 0/15".equals(label(server, gate.east(2))), "Block Tip reads \"" + label(server, gate.east(2)) + "\" for a shut gate part");
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(gate.east(2).north(2), Blocks.REDSTONE_BLOCK.defaultBlockState()));
			context.waitTicks(10);
			check(signal(server, gate.east(3)) == 15, "a gate part with its control fed passed " + signal(server, gate.east(3)) + ", not 15");
			check("Gate, control 15/15".equals(label(server, gate.east(2))), "Block Tip reads \"" + label(server, gate.east(2)) + "\" for an open gate part");
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(gate.east(2).north(2), Blocks.AIR.defaultBlockState()));
			context.waitTicks(10);
			check(signal(server, gate.east(3)) == 0, "a gate part whose control went dark still passed " + signal(server, gate.east(3)));
		}
		context.waitTicks(10);
	}

	/** Copper, the part, copper: fed from the west end, where a redstone block goes. */
	private static void lane(ServerLevel level, BlockPos feed, ItemStack part) {
		level.setBlockAndUpdate(feed.east(1), COPPER);
		level.setBlockAndUpdate(feed.east(2), Main.MINIATURE.defaultBlockState());
		((MiniatureBlockEntity) level.getBlockEntity(feed.east(2))).applyComponentsFromItemStack(part);
		level.setBlockAndUpdate(feed.east(3), COPPER);
	}

	private static ItemStack craft(net.minecraft.server.MinecraftServer s, ServerLevel level, int width, List<ItemLike> items) {
		List<ItemStack> grid = new ArrayList<>();
		for (ItemLike item : items) grid.add(new ItemStack(item));
		CraftingInput input = CraftingInput.of(width, grid.size() / width, grid);
		return s.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level).orElseThrow().value().assemble(input);
	}

	private static String label(TestServerContext server, BlockPos pos) {
		return server.computeOnServer(s -> Miniatures.describe(s.overworld(), pos, s.overworld().getBlockState(pos)));
	}

	/** How many chain cells a cell part's Block Tip says are left: 0 for anything not a cell. */
	private static int chains(String label) {
		if (label == null || !label.startsWith("Cell, ")) return 0;
		return Integer.parseInt(label.substring("Cell, ".length()).split(" ")[0]);
	}

	private static int peak(ClientGameTestContext context, TestServerContext server, BlockPos pos, int ticks) {
		int peak = 0;
		for (int i = 0; i < ticks; i++) {
			context.waitTicks(1);
			peak = Math.max(peak, signal(server, pos));
		}
		return peak;
	}

	private static int signal(TestServerContext server, BlockPos pos) {
		return server.computeOnServer(s -> ConductiveCopper.signalAt(s.overworld(), pos));
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
