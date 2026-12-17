package justfatlard.conductive_copper.gametest;

import justfatlard.conductive_copper.integration.Miniatures;
import justfatlard.minicraft.Looks;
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
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The prebuilt parts, each crafted from its recipe: every one is a real miniature whose cells cost
 * no more than what went in, joins the faces its shape says, and Block Tip names the special ones:
 * capacitors with their charge and capacity, coils, coupled coils, the galvanic cell with its
 * chains left, and the gate with its control.
 *
 * <p>Full level only.
 */
public final class PrebuiltParts implements FabricClientGameTest {

	/** What a part crafted from this ingredient may hold of it, in cells of a size-5 build. */
	private static final int WHOLE = 125, INGOT = WHOLE / 9, BALL = WHOLE / 4;

	private record Part(String name, int width, List<ItemLike> grid, Set<Direction> joins, String label) {}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equals(System.getProperty("pandorical.test.level", "smoke"))) return;

		ItemLike w = Blocks.WOOL.white(), c = Items.COPPER_INGOT, x = Items.AIR;
		Set<Direction> we = EnumSet.of(Direction.WEST, Direction.EAST);
		List<Part> parts = List.of(
			new Part("insulated wire", 3, List.of(c, w, c), we, "Lossless"),
			new Part("insulated elbow", 2, List.of(c, w, x, c), EnumSet.of(Direction.WEST, Direction.NORTH), "Lossless"),
			new Part("insulated riser", 2, List.of(c, w, c, x), EnumSet.of(Direction.WEST, Direction.UP), "Lossless"),
			new Part("insulated tee", 3, List.of(c, w, c, x, c, x), EnumSet.of(Direction.WEST, Direction.EAST, Direction.NORTH), "Lossless"),
			new Part("insulated cross", 3, List.of(x, c, x, c, w, c, x, c, x),
				EnumSet.of(Direction.WEST, Direction.EAST, Direction.NORTH, Direction.SOUTH), "Lossless"),
			new Part("insulated crossover", 2, List.of(c, w, w, c),
				EnumSet.of(Direction.WEST, Direction.EAST, Direction.NORTH, Direction.SOUTH), "2 separate lines"),
			new Part("diode", 3, List.of(w, c, Blocks.LIGHTNING_ROD.weathering().unaffected()), we, "One way, west to east"),
			new Part("fuse", 3, List.of(w, c, Blocks.IRON_CHAIN), we, "Resistance 1"),
			new Part("resistor of 2", 2, List.of(w, Items.COAL), we, "Resistance 2"),
			new Part("resistor of 3", 2, List.of(w, Blocks.IRON_BARS), we, "Resistance 3"),
			new Part("resistor of 5", 2, List.of(w, Blocks.MUD), we, "Resistance 5"),
			new Part("resistor of 6", 2, List.of(w, Items.CLAY_BALL), we, "Resistance 6"),
			// A capacitor's plates and a coil's ring join no faces to each other: each is fed and read at its pins.
			new Part("glass capacitor", 2, List.of(w, c, c, Blocks.GLASS), EnumSet.noneOf(Direction.class), "Capacitor 0/15, holds 4"),
			new Part("terracotta capacitor", 2, List.of(w, c, c, Blocks.TERRACOTTA), EnumSet.noneOf(Direction.class), "Capacitor 0/15, holds 7"),
			new Part("coil", 3, List.of(w, c, Items.IRON_INGOT), EnumSet.noneOf(Direction.class), "Coil"),
			new Part("coupled coils", 2, List.of(w, c, c, Items.IRON_INGOT), EnumSet.noneOf(Direction.class), "Coupled"),
			// A cell's copper has one pin, so it joins nothing to anything.
			new Part("galvanic cell", 3, List.of(w, c, Blocks.IRON_CHAIN, Blocks.POTENT_SULFUR, Items.WATER_BUCKET, x),
				EnumSet.noneOf(Direction.class), "Cell, 3 chains left"),
			// A gate passes nothing until its control is fed, so it joins no faces.
			new Part("quartz gate", 3, List.of(w, c, Blocks.QUARTZ_PILLAR), EnumSet.noneOf(Direction.class), "Gate, control 0/15"));

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			BlockPos spawn = server.computeOnServer(s -> connection.getServerPlayer().blockPosition());
			BlockPos origin = new BlockPos(spawn.getX() - 8, 200, spawn.getZ() - 8);

			for (int i = 0; i < parts.size(); i++) {
				Part part = parts.get(i);
				BlockPos at = origin.south(i * 3);
				String problem = server.computeOnServer(s -> {
					ServerLevel level = s.overworld();
					List<ItemStack> grid = new ArrayList<>();
					for (ItemLike item : part.grid()) grid.add(new ItemStack(item));
					CraftingInput input = CraftingInput.of(part.width(), grid.size() / part.width(), grid);
					var recipe = s.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level);
					if (recipe.isEmpty()) return "no recipe makes it";
					ItemStack made = recipe.get().value().assemble(input);
					Miniature built = Looks.of(made).map(Looks::off).orElse(null);
					if (built == null) {
						var tag = made.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA).copyTag().get("miniature");
						return "the recipe makes " + made + ", not a miniature: "
							+ Miniature.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, tag).error().map(e -> e.message()).orElse("no error");
					}

					// What went in covers what is inside.
					Map<Block, Integer> may = new HashMap<>();
					for (ItemStack stack : grid) {
						if (stack.isEmpty()) continue;
						for (var entry : covers(stack).entrySet()) may.merge(entry.getKey(), entry.getValue(), Integer::sum);
					}
					Map<Block, Integer> has = new HashMap<>();
					for (int y = 0; y < built.height(); y++) for (int z = 0; z < built.n(); z++) for (int xx = 0; xx < built.n(); xx++) {
						var cell = built.at(xx, y, z);
						if (!cell.isAir()) has.merge(cell.getBlock(), 1, Integer::sum);
					}
					for (var entry : has.entrySet()) {
						if (entry.getValue() > may.getOrDefault(entry.getKey(), 0)) {
							return "it holds " + entry.getValue() + " cells of " + entry.getKey() + " for " + may.getOrDefault(entry.getKey(), 0) + " paid";
						}
					}

					level.setBlockAndUpdate(at.below(), Blocks.STONE.defaultBlockState());
					level.setBlockAndUpdate(at, Main.MINIATURE.defaultBlockState());
					((MiniatureBlockEntity) level.getBlockEntity(at)).applyComponentsFromItemStack(made);
					Set<Direction> joins = EnumSet.noneOf(Direction.class);
					for (Direction from : Direction.values()) {
						for (Miniatures.Exit exit : Miniatures.joined(level, at, from)) {
							joins.add(from);
							joins.add(exit.face());
						}
					}
					if (!joins.equals(part.joins())) return "it joins " + joins + ", not " + part.joins();
					String label = Miniatures.describe(level, at, level.getBlockState(at));
					if (!part.label().equals(label)) return "Block Tip reads \"" + label + "\", not \"" + part.label() + "\"";
					return null;
				});
				check(problem == null, "the " + part.name() + ": " + problem);
			}
		}
		context.waitTicks(10);
	}

	/** The cells one of this ingredient pays for. */
	private static Map<Block, Integer> covers(ItemStack stack) {
		if (stack.is(Items.COPPER_INGOT)) return Map.of(Blocks.COPPER_BLOCK.weathering().unaffected(), INGOT);
		if (stack.is(Items.COAL) || stack.is(Items.CHARCOAL)) return Map.of(Blocks.COAL_BLOCK, INGOT);
		if (stack.is(Items.CLAY_BALL)) return Map.of(Blocks.CLAY, BALL);
		if (stack.is(Items.IRON_INGOT)) return Map.of(Blocks.IRON_BLOCK, INGOT);
		if (stack.is(Items.WATER_BUCKET)) return Map.of(Blocks.WATER, WHOLE);
		if (stack.getItem() instanceof net.minecraft.world.item.BlockItem block) return Map.of(block.getBlock(), WHOLE);
		return Map.of();
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
