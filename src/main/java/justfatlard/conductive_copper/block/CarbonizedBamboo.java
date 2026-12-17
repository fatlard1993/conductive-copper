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
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

/**
 * Bamboo charred in a furnace: carbonized bamboo, four of which pack into a piece of charcoal, and
 * which placed as it is stands as a thin stalk, the filament of a lamp.
 */
public final class CarbonizedBamboo {
	private CarbonizedBamboo() {}

	public static final Block BLOCK = new Filament(BlockBehaviour.Properties.of()
		.mapColor(MapColor.COLOR_BLACK).strength(0.5f).sound(BlockSoundSets.BAMBOO).noOcclusion()
		.setId(ResourceKey.create(Registries.BLOCK, id("carbonized_bamboo"))));

	public static final Item ITEM = new BlockItem(BLOCK, new Item.Properties()
		.setId(ResourceKey.create(Registries.ITEM, id("carbonized_bamboo"))));

	private static Identifier id(String name) {
		return Identifier.fromNamespaceAndPath(ConductiveCopper.MOD_ID, name);
	}

	public static void register() {
		String name = ConductiveCopper.MOD_ID + ":carbonized_bamboo";
		// The chain is the vanilla stand-in: a thin rod on an axis, as this is.
		PandoricalApi.content().registerBlock(name, new BlockRegistration().baseBlock("minecraft:iron_chain"));
		PandoricalApi.content().registerItem(name, new ItemRegistration().model(ConductiveCopper.MOD_ID + ":item/carbonized_bamboo"));

		Registry.register(BuiltInRegistries.BLOCK, id("carbonized_bamboo"), BLOCK);
		Registry.register(BuiltInRegistries.ITEM, id("carbonized_bamboo"), ITEM);

		ConductiveCopper.addConductor(BLOCK, ConductiveCopper.CARBON);

		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS).register(output -> output.insertAfter(Items.CHARCOAL, ITEM));
	}
}
