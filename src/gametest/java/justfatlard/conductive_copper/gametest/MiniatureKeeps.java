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
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.List;

/**
 * A capacitor part's charge outlasts a save and reload, as a full-size capacitor's does: charged,
 * its feed cut, the world closed and opened again, its far line still carries the charge.
 *
 * <p>Full level only.
 */
public final class MiniatureKeeps implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equals(System.getProperty("pandorical.test.level", "smoke"))) return;

		BlockPos cap;
		int charged;
		TestWorldSave save;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			save = world.getWorldSave();
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			BlockPos spawn = server.computeOnServer(s -> connection.getServerPlayer().blockPosition());
			cap = new BlockPos(spawn.getX() - 6, 200, spawn.getZ() - 6);
			BlockPos lane = cap;
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withSuppressedOutput(), "weather clear");
				for (int x = -1; x <= 5; x++) for (int z = -1; z <= 1; z++) for (int y = -1; y <= 1; y++) {
					level.setBlockAndUpdate(lane.offset(x, y, z), (y == -1 ? Blocks.STONE : Blocks.AIR).defaultBlockState());
				}
				List<ItemStack> grid = new ArrayList<>();
				for (var item : List.of(Blocks.WOOL.white(), Items.COPPER_INGOT, Items.COPPER_INGOT, Blocks.GLASS)) grid.add(new ItemStack(item));
				CraftingInput input = CraftingInput.of(2, 2, grid);
				ItemStack part = s.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level).orElseThrow().value().assemble(input);
				level.setBlockAndUpdate(lane.east(1), Blocks.COPPER_BLOCK.waxed().unaffected().defaultBlockState());
				level.setBlockAndUpdate(lane.east(2), Main.MINIATURE.defaultBlockState());
				((MiniatureBlockEntity) level.getBlockEntity(lane.east(2))).applyComponentsFromItemStack(part);
				level.setBlockAndUpdate(lane.east(3), Blocks.COPPER_BLOCK.waxed().unaffected().defaultBlockState());
				level.setBlockAndUpdate(lane, Blocks.REDSTONE_BLOCK.defaultBlockState());
			});
			int waited = 0;
			while (waited < 400 && charge(server, lane) < 13) {
				context.waitTicks(10);
				waited += 10;
			}
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(lane, Blocks.STONE.defaultBlockState()));
			context.waitTicks(30);
			charged = charge(server, lane);
			check(charged >= 10, "the capacitor part charged only to " + charged + " before the save");
		}

		try (TestSingleplayerContext world = save.open()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			context.waitTicks(30);
			int kept = charge(server, cap);
			check(kept >= charged - 2 && kept > 0, "the capacitor part held " + charged + " when saved and " + kept + " after loading");
			int line = server.computeOnServer(s -> ConductiveCopper.signalAt(s.overworld(), cap.east(3)));
			check(line >= charged - 2, "the capacitor part's line carried " + line + " after loading, against a charge of " + kept);
		}
		context.waitTicks(10);
	}

	/** What the part gives the copper at its east pin. */
	private static int charge(TestServerContext server, BlockPos lane) {
		return server.computeOnServer(s -> Miniatures.sourceAt(s.overworld(), lane.east(2), Direction.EAST));
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
