package justfatlard.conductive_copper;

import justfatlard.conductive_copper.mixin.LightningTargets;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;

/**
 * Metal armour draws lightning. In a thunderstorm, a player out in the rain in iron, chainmail,
 * gold, copper or netherite is struck more often, a little more for each piece; leather, turtle
 * shell and bare skin add nothing. A lightning rod in range still takes the strike, as it takes
 * every strike near it.
 *
 * <p>A full set draws a strike every two and a half minutes or so of standing in the storm.
 */
public final class Storms {
	private Storms() {}

	public static final TagKey<Item> DRAWS_LIGHTNING =
		TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(ConductiveCopper.MOD_ID, "draws_lightning"));

	/** One chance in this many, each tick, for each piece of metal worn. */
	private static final int ODDS_PER_PIECE = 12000;

	private static final EquipmentSlot[] ARMOUR = {
		EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
	};

	public static void tick(ServerLevel level) {
		if (!level.isThundering()) return;

		for (ServerPlayer player : level.players()) {
			if (player.isSpectator()) continue;
			BlockPos head = player.blockPosition().above();
			if (!level.isRainingAt(head)) continue;

			int pieces = 0;
			for (EquipmentSlot slot : ARMOUR) {
				if (player.getItemBySlot(slot).is(DRAWS_LIGHTNING)) pieces++;
			}
			if (pieces == 0 || level.getRandom().nextInt(ODDS_PER_PIECE) >= pieces) continue;

			BlockPos target = ((LightningTargets) level).conductiveCopper$findLightningTargetAround(player.blockPosition());
			LightningBolt bolt = EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.EVENT);
			if (bolt == null) continue;
			bolt.snapTo(Vec3.atBottomCenterOf(target));
			level.addFreshEntity(bolt);
		}
	}
}
