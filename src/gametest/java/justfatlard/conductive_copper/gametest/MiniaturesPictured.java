package justfatlard.conductive_copper.gametest;

import justfatlard.minicraft.Miniature;
import justfatlard.minicraft.Looks;
import justfatlard.minicraft.MiniatureBlock;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The docs' pictures of the prebuilt parts: one of them between two lines, and what is
 * inside four of them, stood up in whole blocks with the top half off. Taken only with
 * -Ppictures; {@code site/shots/take miniatures} runs it.
 */
public final class MiniaturesPictured implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		Map<String, Consumer<Stage>> scenes = new LinkedHashMap<>();
		scenes.put("crossover", MiniaturesPictured::crossover);
		scenes.put("inside", MiniaturesPictured::inside);
		Stage.play(context, scenes);
	}

	private static ItemStack part(MinecraftServer server, String name) {
		var recipe = server.getRecipeManager().byKey(ResourceKey.create(Registries.RECIPE, Identifier.fromNamespaceAndPath("conductive_copper", "part_" + name)));
		Stage.check(recipe.isPresent(), "no recipe for " + name);
		return ((CraftingRecipe) recipe.get().value()).assemble(CraftingInput.EMPTY);
	}

	private static void stand(Stage stage, String name, int east, int up, int south) {
		stage.server.runOnServer(s -> MiniatureBlock.stand(s.overworld(), stage.at(east, up, south), part(s, name)));
		stage.context.waitTicks(2);
	}

	/** One line west to east with its lever on, another north to south with its lever off, through one block. */
	private static void crossover(Stage stage) {
		stage.floor(7, 4, 5);
		stand(stage, "insulated_crossover", 0, 0, 0);
		stage.set(-1, 0, 0, "waxed_copper_block");
		stage.set(1, 0, 0, "waxed_copper_block");
		stage.set(0, 0, -1, "waxed_copper_block");
		stage.set(0, 0, 1, "waxed_copper_block");
		stage.set(-2, 0, 0, "lever[face=floor,facing=east]");
		stage.set(0, 0, -2, "lever[face=floor,facing=south]");
		stage.set(2, 0, 0, "redstone_lamp");
		stage.set(0, 0, 2, "redstone_lamp");
		stage.context.waitTicks(10);
		stage.lever(-2, 0, 0);
		stage.context.waitTicks(10);
		Stage.check(stage.lit(2, 0, 0), "the crossover did not carry its line across");
		Stage.check(!stage.lit(0, 0, 2), "the crossover let one line into the other");
		stage.look(stage.point(2.4, 4.4, 5.8), stage.point(0.4, 0.2, 0.5));
		stage.snap("an-insulated-crossover");
	}

	private static void inside(Stage stage) {
		stage.floor(9, 9, 6);
		String[] open = {"diode", "fuse", "capacitor_glass", "coil"};
		for (int i = 0; i < open.length; i++) {
			String name = open[i];
			int west = i % 2 == 0 ? -6 : 1, north = i / 2 == 0 ? -7 : 0;
			stage.server.runOnServer(s -> {
				Miniature built = Looks.of(part(s, name)).map(Looks::off).orElseThrow();
				for (int up = 0; up <= built.n() / 2; up++) for (int south = 0; south < built.n(); south++) for (int east = 0; east < built.n(); east++) {
					BlockState cell = built.at(east, up, south);
					s.overworld().setBlock(stage.at(west + east, up, north + south), cell, Block.UPDATE_ALL);
				}
			});
		}
		stage.server.runCommand("time set 6000");
		stage.look(stage.point(-0.5, 20, 6.5), stage.point(-0.5, 2, -0.8));
		stage.snap("inside-four-parts");
	}
}
