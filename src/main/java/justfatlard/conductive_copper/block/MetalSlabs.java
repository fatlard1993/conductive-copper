package justfatlard.conductive_copper.block;

import justfatlard.conductive_copper.ConductiveCopper;
import justfatlard.pandorical.api.BlockRegistration;
import justfatlard.pandorical.api.ItemRegistration;
import justfatlard.pandorical.api.PandoricalApi;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** Gold and iron cut to slabs, so a lossless or a cheap line can run under a floor as copper's can. */
public final class MetalSlabs {
	private MetalSlabs() {}

	public static final Block GOLD_SLAB = slab("gold_slab", Blocks.GOLD_BLOCK);
	public static final Block IRON_SLAB = slab("iron_slab", Blocks.IRON_BLOCK);

	private static Block slab(String name, Block source) {
		return new SlabBlock(BlockBehaviour.Properties.ofFullCopy(source)
			.setId(ResourceKey.create(Registries.BLOCK, id(name))));
	}

	private static Identifier id(String name) {
		return Identifier.fromNamespaceAndPath(ConductiveCopper.MOD_ID, name);
	}

	public static void register() {
		register("gold_slab", GOLD_SLAB, Blocks.GOLD_BLOCK);
		register("iron_slab", IRON_SLAB, Blocks.IRON_BLOCK);
		PandoricalApi.content().registerModAssets(ConductiveCopper.MOD_ID);

		ConductiveCopper.addConductor(GOLD_SLAB, 0);
		ConductiveCopper.addConductor(IRON_SLAB, ConductiveCopper.IRON);
		justfatlard.conductive_copper.Heat.conducts(IRON_SLAB, ConductiveCopper.IRON);

		// Each straight after its block, where the game follows a building block with its slab.
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.BUILDING_BLOCKS).register(output -> {
			output.insertAfter(Items.GOLD_BLOCK, GOLD_SLAB);
			output.insertAfter(Items.IRON_BLOCK, IRON_SLAB);
		});
	}

	private static void register(String name, Block block, Block source) {
		PandoricalApi.content().registerBlock(ConductiveCopper.MOD_ID + ":" + name, new BlockRegistration()
			.baseBlock(BuiltInRegistries.BLOCK.getKey(source).toString()));
		PandoricalApi.content().registerItem(ConductiveCopper.MOD_ID + ":" + name, new ItemRegistration()
			.model(ConductiveCopper.MOD_ID + ":block/" + name));

		Registry.register(BuiltInRegistries.BLOCK, id(name), block);
		Registry.register(BuiltInRegistries.ITEM, id(name), new BlockItem(block, new Item.Properties()
			.setId(ResourceKey.create(Registries.ITEM, id(name))).useBlockDescriptionPrefix()));
	}
}
