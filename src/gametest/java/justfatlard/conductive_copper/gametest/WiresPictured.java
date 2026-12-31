package justfatlard.conductive_copper.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The docs' pictures of what carries a signal and how far: rows of metal with a lamp over every
 * block, so a row is lit as far as its signal goes; two pools; the dark mast; and Block Tip's card
 * where it is loaded. Taken only with -Ppictures; {@code site/shots/take wires} runs it.
 */
public final class WiresPictured implements FabricClientGameTest {
	private static final int LONG = 16;

	@Override
	public void runTest(ClientGameTestContext context) {
		Map<String, Consumer<Stage>> scenes = new LinkedHashMap<>();
		scenes.put("weathering", stage -> rows(stage, "how-far-copper-carries",
			new String[] {"waxed_copper_block", "waxed_exposed_copper", "waxed_weathered_copper", "waxed_oxidized_copper"}, new int[] {16, 14, 7, 4}));
		scenes.put("metals", stage -> rows(stage, "gold-coal-and-iron",
			new String[] {"gold_block", "coal_block", "iron_bars[east=true,west=true]"}, new int[] {16, 7, 4}));
		scenes.put("pools", WiresPictured::pools);
		scenes.put("mast", WiresPictured::mast);
		scenes.put("tip", WiresPictured::tip);
		Stage.play(context, scenes);
	}

	/** A wall of rows, the first at the top, each fed by the block of redstone at its west end. */
	private static void rows(Stage stage, String name, String[] metals, int[] reaches) {
		int top = metals.length * 3;
		stage.floor(11, 3, 4);
		stage.fill(-9, 0, 0, 9, top, 0, "deepslate_tiles");
		for (int row = 0; row < metals.length; row++) {
			int up = top - 2 - row * 3;
			stage.fill(-7, up, 0, -8 + LONG, up, 0, metals[row]);
			stage.fill(-7, up + 1, 0, -8 + LONG, up + 1, 0, "redstone_lamp");
			stage.set(-8, up, 0, "redstone_block");
		}
		stage.context.waitTicks(20);
		for (int row = 0; row < metals.length; row++) {
			int up = top - 2 - row * 3, reach = 0;
			for (int i = 0; i < LONG; i++) if (stage.lit(-7 + i, up + 1, 0)) reach++;
			Stage.check(reach == reaches[row], metals[row] + " lit " + reach + " lamps, not " + reaches[row]);
		}
		double middle = (top + 1) / 2.0;
		stage.look(stage.point(0.5, middle, metals.length * 3 + 8.5), stage.point(0.5, middle, 0));
		stage.snap(name);
	}

	/** Two pools four blocks across: plain water on the left, potent sulfur under the right. */
	private static void pools(Stage stage) {
		stage.floor(8, 4, 4);
		for (int west : new int[] {-7, 1}) {
			boolean sulfur = west > 0;
			for (int south = -1; south <= 1; south++) stage.fill(west + 1, -2, south, west + 4, -2, south, sulfur ? "potent_sulfur" : "stone_bricks");
			stage.set(west, -1, 0, "waxed_copper_block");
			stage.set(west + 5, -1, 0, "waxed_copper_block");
			stage.fill(west + 1, -1, -1, west + 4, -1, 1, "water");
			stage.set(west, 0, 0, "lever[face=floor,facing=east]");
			stage.set(west + 5, 0, 0, "redstone_lamp");
		}
		stage.context.waitTicks(10);
		stage.lever(-7, 0, 0);
		stage.lever(1, 0, 0);
		stage.context.waitTicks(20);
		Stage.check(!stage.lit(-2, 0, 0) && stage.lit(6, 0, 0), "the lamps are not dark past plain water and lit past sulfur water");
		stage.look(stage.point(0, 6, 10.5), stage.point(0, -0.6, 0));
		stage.snap("sulfur-water");
	}

	/** The mast a villager raises, and the same one with a single block scraped. */
	private static void mast(Stage stage) {
		stage.floor(6, 3, 3);
		for (int east : new int[] {-3, 2}) {
			for (int up = 0; up < 5; up++) stage.set(east, up, 0, east > 0 && up == 1 ? "waxed_weathered_copper" : "waxed_oxidized_copper");
			stage.set(east, 5, 0, "redstone_lamp");
			stage.set(east, 0, 1, "lever[face=wall,facing=south]");
		}
		stage.context.waitTicks(10);
		stage.lever(-3, 0, 1);
		stage.lever(2, 0, 1);
		stage.context.waitTicks(10);
		Stage.check(!stage.lit(-3, 5, 0) && stage.lit(2, 5, 0), "the scraped mast is not the only one lit");
		stage.look(stage.point(0, 3.4, 11.5), stage.point(0, 2.7, 0));
		stage.snap("the-dark-mast");
	}

	/** What a player sees looking at a weathered line, with Block Tip installed. */
	private static void tip(Stage stage) {
		Stage.check(net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("block-tip"), "Block Tip is not loaded");
		stage.floor(8, 4, 4);
		stage.set(-4, 0, 0, "lever[face=floor,facing=east]");
		stage.set(-3, 0, 0, "waxed_copper_block");
		stage.set(-2, 0, 0, "waxed_exposed_copper");
		stage.set(-1, 0, 0, "waxed_exposed_copper");
		stage.set(0, 0, 0, "waxed_weathered_copper");
		stage.set(1, 0, 0, "waxed_weathered_copper");
		stage.set(2, 0, 0, "waxed_copper_block");
		stage.set(3, 0, 0, "redstone_lamp");
		stage.context.waitTicks(10);
		stage.lever(-4, 0, 0);
		stage.server.runCommand("gamemode creative @a");
		stage.context.runOnClient(client -> client.gui.hud.toggle());
		Vec3 feet = stage.point(0.5, 0, 3.2);
		stage.look(feet.add(0, 1.62, 0), stage.point(0.5, 0.6, 0.9));
		stage.context.waitTicks(30);
		stage.snap("block-tip-on-a-line");
		stage.context.runOnClient(client -> client.gui.hud.toggle());
		stage.server.runCommand("gamemode spectator @a");
	}
}
