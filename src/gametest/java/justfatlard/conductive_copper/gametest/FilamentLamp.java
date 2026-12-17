package justfatlard.conductive_copper.gametest;

import justfatlard.conductive_copper.ConductiveCopper;
import justfatlard.conductive_copper.block.CarbonizedBamboo;
import justfatlard.conductive_copper.block.Filament;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/**
 * The bamboo filament: bamboo chars in a furnace to carbonized bamboo, four of which make a piece of
 * charcoal; a stalk of it shut in glass glows as bright as the signal reaching it, is dark open to
 * the air or turned across its feed, and fades step by step with a capacitor emptying into it.
 *
 * <p>Full level only.
 */
public final class FilamentLamp implements FabricClientGameTest {

	private static final int SETTLE = 8;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equals(System.getProperty("pandorical.test.level", "smoke"))) return;

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			BlockPos spawn = server.computeOnServer(s -> connection.getServerPlayer().blockPosition());
			BlockPos origin = new BlockPos(spawn.getX() - 10, 200, spawn.getZ() - 10);
			BlockState copper = Blocks.COPPER_BLOCK.waxed().unaffected().defaultBlockState();

			// Bamboo smelts to carbonized bamboo, and four of that make a piece of charcoal.
			boolean smelts = server.computeOnServer(s -> s.getRecipeManager()
				.getRecipeFor(RecipeType.SMELTING, new SingleRecipeInput(new ItemStack(Items.BAMBOO)), s.overworld())
				.map(holder -> holder.id().equals(recipe("carbonized_bamboo"))).orElse(false));
			check(smelts, "bamboo does not smelt to carbonized bamboo");
			boolean charcoal = server.computeOnServer(s -> s.getRecipeManager().byKey(recipe("charcoal_from_carbonized_bamboo")).isPresent());
			check(charcoal, "carbonized bamboo makes no charcoal");

			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (int x = -2; x <= 10; x++) for (int z = -2; z <= 14; z++) for (int y = -1; y <= 2; y++) {
					level.setBlockAndUpdate(origin.offset(x, y, z), (y == -1 ? Blocks.STONE : Blocks.AIR).defaultBlockState());
				}
			});
			context.waitTicks(SETTLE);

			// Fed straight off a redstone block, and fed through an iron chain that costs 3: each
			// glows what reaches it, and goes dark with its feed.
			BlockPos near = origin, far = origin.south(4);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(near, Blocks.REDSTONE_BLOCK.defaultBlockState());
				level.setBlockAndUpdate(near.east(), copper);
				bulb(level, near.east(2));
				level.setBlockAndUpdate(far, Blocks.REDSTONE_BLOCK.defaultBlockState());
				level.setBlockAndUpdate(far.east(1), copper);
				level.setBlockAndUpdate(far.east(2), Blocks.IRON_CHAIN.defaultBlockState().setValue(net.minecraft.world.level.block.ChainBlock.AXIS, Direction.Axis.X));
				level.setBlockAndUpdate(far.east(3), copper);
				bulb(level, far.east(4));
			});
			context.waitTicks(SETTLE);
			int nearGlow = glow(server, near.east(2)), farGlow = glow(server, far.east(4));
			int nearSignal = server.computeOnServer(s -> ConductiveCopper.signalAt(s.overworld(), near.east(2)));
			check(nearGlow > 0 && nearGlow == nearSignal, "a sealed filament glows " + nearGlow + " with " + nearSignal + " reaching it");
			check(farGlow > 0 && farGlow < nearGlow, "a filament fed through iron glows " + farGlow + ", not dimmer than " + nearGlow);
			int light = server.computeOnServer(s -> s.overworld().getBlockState(near.east(2)).getLightEmission());
			check(light == nearGlow, "a filament glowing " + nearGlow + " gives light " + light);
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(near, Blocks.STONE.defaultBlockState()));
			context.waitTicks(SETTLE);
			check(glow(server, near.east(2)) == 0, "a filament stayed lit with its feed gone");

			// Open to the air above, it is no bulb: dark, though the signal reaches it.
			BlockPos open = origin.south(8);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(open, Blocks.REDSTONE_BLOCK.defaultBlockState());
				level.setBlockAndUpdate(open.east(), copper);
				bulb(level, open.east(2));
				level.setBlockAndUpdate(open.east(2).above(), Blocks.AIR.defaultBlockState());
			});
			context.waitTicks(SETTLE);
			check(glow(server, open.east(2)) == 0, "a filament open to the air glowed");

			// Turned across its feed, its ends meet glass, not the copper: dark.
			BlockPos across = origin.south(10).east(6);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(across, Blocks.REDSTONE_BLOCK.defaultBlockState());
				level.setBlockAndUpdate(across.east(), copper);
				bulb(level, across.east(2));
				level.setBlockAndUpdate(across.east(2), CarbonizedBamboo.BLOCK.defaultBlockState().setValue(Filament.AXIS, Direction.Axis.Z));
			});
			context.waitTicks(SETTLE);
			check(glow(server, across.east(2)) == 0, "a filament turned across its feed glowed");

			// A capacitor of one wool block, charged and then cut off, fades its filament a step at a time.
			BlockPos cap = origin.south(12);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(cap, Blocks.REDSTONE_BLOCK.defaultBlockState());
				level.setBlockAndUpdate(cap.east(1), copper);
				level.setBlockAndUpdate(cap.east(2), Blocks.WOOL.white().defaultBlockState());
				level.setBlockAndUpdate(cap.east(3), copper);
				bulb(level, cap.east(4));
			});
			context.waitTicks(100);
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(cap, Blocks.STONE.defaultBlockState()));
			List<Integer> seen = new ArrayList<>();
			for (int t = 0; t < 60; t++) {
				context.waitTicks(5);
				seen.add(glow(server, cap.east(4)));
			}
			check(seen.get(0) > 0, "a filament on a charged capacitor was dark");
			for (int i = 1; i < seen.size(); i++) {
				int drop = seen.get(i - 1) - seen.get(i);
				check(drop >= 0 && drop <= 1, "a filament on an emptying capacitor went " + seen.get(i - 1) + " to " + seen.get(i) + ": " + seen);
			}
			check(seen.get(0) - seen.get(seen.size() - 1) >= 3, "a filament on an emptying capacitor did not fade: " + seen);
		}
		context.waitTicks(10);
	}

	/** A filament lying east to west, with glass on all but its west end, where its feed comes in. */
	private static void bulb(ServerLevel level, BlockPos pos) {
		for (Direction dir : Direction.values()) {
			if (dir != Direction.WEST) level.setBlockAndUpdate(pos.relative(dir), Blocks.GLASS.defaultBlockState());
		}
		level.setBlockAndUpdate(pos, CarbonizedBamboo.BLOCK.defaultBlockState().setValue(Filament.AXIS, Direction.Axis.X));
	}

	private static int glow(TestServerContext server, BlockPos pos) {
		return server.computeOnServer(s -> {
			BlockState state = s.overworld().getBlockState(pos);
			return state.hasProperty(Filament.GLOW) ? state.getValue(Filament.GLOW) : -1;
		});
	}

	private static ResourceKey<net.minecraft.world.item.crafting.Recipe<?>> recipe(String name) {
		return ResourceKey.create(Registries.RECIPE, Identifier.fromNamespaceAndPath(ConductiveCopper.MOD_ID, name));
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
