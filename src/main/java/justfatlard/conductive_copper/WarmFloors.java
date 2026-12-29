package justfatlard.conductive_copper;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;

/**
 * Standing on metal: warm metal thaws whoever stands on it, so Freezing cannot build up there,
 * whether from powder snow or a frost giant's ice; hot metal burns, as a magma block does, unless
 * they step carefully or cannot burn.
 */
public final class WarmFloors {
	private WarmFloors() {}

	public static void tick(LivingEntity entity) {
		if (!(entity.level() instanceof ServerLevel level) || !entity.onGround() || entity.isSpectator()) return;
		BlockPos on = entity.getOnPos();
		// Asking for a block of land still being made holds the server until it is.
		if (level.getChunkSource().getChunkNow(on.getX() >> 4, on.getZ() >> 4) == null || !Heat.carries(level.getBlockState(on))) return;

		int temperature = Heat.at(level, on);
		if (temperature < Heat.WARM) return;

		if (entity.getTicksFrozen() > 0) entity.setTicksFrozen(0);
		if (temperature >= Heat.HOT && !entity.isSteppingCarefully() && !entity.fireImmune()) {
			entity.hurtServer(level, level.damageSources().hotFloor(), 1);
		}
	}
}
