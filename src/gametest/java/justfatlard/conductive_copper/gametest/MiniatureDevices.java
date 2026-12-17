package justfatlard.conductive_copper.gametest;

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
 * A capacitor, a coil and coupled coils built inside miniatures, crafted from their recipes, each
 * fed at its west pin from a redstone block through copper and read at its east pin.
 *
 * <ul>
 * <li>Capacitor: the east line is dead until the charge builds, then live; Block Tip shows the
 * charge; with the feed cut the east line stays live on the charge.
 * <li>Coil: the east line builds up rather than at once, holds a moment when the feed is cut, and
 * kicks to full strength; then dies.
 * <li>Coupled coils: feeding the lower coil pulses the upper coil's line, a steady feed leaves it
 * dark, cutting the feed pulses it again.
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
			BlockPos cap = origin, coil = origin.south(4), pair = origin.south(8);
			ItemLike w = Blocks.WOOL.white(), c = Items.COPPER_INGOT;

			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (int x = -1; x <= 6; x++) for (int z = -2; z <= 10; z++) for (int y = -1; y <= 2; y++) {
					level.setBlockAndUpdate(origin.offset(x, y, z), (y == -1 ? Blocks.STONE : Blocks.AIR).defaultBlockState());
				}
				lane(level, cap, craft(s, level, 2, List.of(w, c, c, Blocks.GLASS)));
				lane(level, coil, craft(s, level, 3, List.of(w, c, Items.IRON_INGOT)));
				lane(level, pair, craft(s, level, 2, List.of(w, c, c, Items.IRON_INGOT)));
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
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(coil, Blocks.REDSTONE_BLOCK.defaultBlockState()));
			context.waitTicks(4);
			int early = signal(server, coil.east(3));
			check(early < 15, "a coil part carried the full signal at once");
			context.waitTicks(80);
			check(signal(server, coil.east(3)) >= 14, "a coil part fed for four seconds carried only " + signal(server, coil.east(3)));
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(coil, Blocks.STONE.defaultBlockState()));
			int kick = peak(context, server, coil.east(3), 6);
			check(kick == 15, "a coil part whose feed was cut kicked its line only to " + kick);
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
