package justfatlard.conductive_copper;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A wet creature touching a live conductor is hurt by it: standing on powered copper in the rain
 * or with its feet in water, or swimming in water that carries a signal. A frog is the exception;
 * it only twitches ({@link Frogs}).
 *
 * <p>Wet is the game's own wet, in water or rain, so a dry mob crosses a live floor unharmed and
 * a carpet laid over it keeps everyone off the copper. A bubble column carries a signal as water
 * does, but its gas wraps whoever rides it up off the metal, so the lift over live metal is safe
 * to ride; its lowest block, against the metal, shocks as any live water does. Read every ten ticks, which is as often
 * as a creature can be hurt at all.
 */
public final class Shocks {
	private Shocks() {}

	public static final ResourceKey<DamageType> SHOCK =
		ResourceKey.create(Registries.DAMAGE_TYPE, Identifier.fromNamespaceAndPath(ConductiveCopper.MOD_ID, "shock"));

	private static final int EVERY = 10;

	/**
	 * Whether this is wool or carpet soaked through, by rain falling on it or water beside it, so it
	 * insulates no longer. Wool soaks water up; dry, it keeps whoever stands on it off the metal.
	 */
	public static boolean soaked(net.minecraft.world.level.Level level, BlockPos pos, BlockState state) {
		if (!state.is(net.minecraft.tags.BlockTags.WOOL_CARPETS) && !state.is(net.minecraft.tags.BlockTags.WOOL)) return false;
		if (level.isRainingAt(pos.above())) return true;
		for (Direction dir : Direction.values()) {
			BlockPos next = pos.relative(dir);
			if (ConductiveCopper.loaded(level, next) && ConductiveCopper.isWater(level.getBlockState(next))) return true;
		}
		return false;
	}

	public static void tick(LivingEntity entity) {
		if (!(entity.level() instanceof ServerLevel level)) return;
		if ((entity.tickCount + entity.getId()) % EVERY != 0) return;
		if (entity.isSpectator() || !entity.isInWaterOrRain() || Frogs.isFrog(entity)) return;

		int strength = 0;
		BlockPos feet = entity.blockPosition();
		BlockState wet = level.getBlockState(feet);
		boolean riding = wet.is(Blocks.BUBBLE_COLUMN) && level.getBlockState(feet.below()).is(Blocks.BUBBLE_COLUMN);
		if (entity.isInWater() && LiveWater.mayBeLive(level, feet) && ConductiveCopper.isWater(wet) && !riding) {
			strength = ConductiveCopper.signalAt(level, feet);
		}
		if (strength == 0 && entity.onGround()) {
			BlockPos on = entity.getOnPos();
			BlockState under = level.getBlockState(on);
			if (ConductiveCopper.isConductor(under, Direction.UP)) strength = ConductiveCopper.signalAt(level, on);
			// Carpet soaked through no longer keeps anyone off the copper under it.
			else if (soaked(level, on, under)) strength = ConductiveCopper.signalAt(level, on.below());
		}
		if (strength <= 0) return;

		DamageSource source = new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(SHOCK));
		entity.hurtServer(level, source, strength >= 8 ? 2 : 1);
		level.sendParticles(ParticleTypes.ELECTRIC_SPARK, entity.getX(), entity.getY() + entity.getBbHeight() / 2, entity.getZ(),
			6, entity.getBbWidth() / 2, entity.getBbHeight() / 2, entity.getBbWidth() / 2, 0.1);
	}
}
