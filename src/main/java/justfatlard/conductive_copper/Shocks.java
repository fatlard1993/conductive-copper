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
 * A wet creature standing on metal carrying {@link ConductiveCopper#SHOCKS} or more is hurt by it, in
 * the rain or with its feet in water, and so is one swimming in water carrying that much. A frog is
 * the exception; it only twitches ({@link Frogs}).
 *
 * <p>Redstone's own fifteen never shocks: only lightning and a coil's spike lift metal past
 * it, a kick or a transformer stepping up, so an electric fence is a coil pulsed, as a real fence's energiser is,
 * and more turns carry the shock further down a line that loses some each block. Water loses two to
 * five a block, so a lever never makes it dangerous, but a strong spike electrifies a block or two of it.
 * Wet is the game's own wet, in water or rain, so a dry mob crosses a live floor unharmed
 * and a carpet laid over it keeps everyone off the copper. Whoever rides a bubble column up is
 * off the metal, though the column's lowest block, against it, is live water.
 */
public final class Shocks {
	private Shocks() {}

	public static final ResourceKey<DamageType> SHOCK =
		ResourceKey.create(Registries.DAMAGE_TYPE, Identifier.fromNamespaceAndPath(ConductiveCopper.MOD_ID, "shock"));

	/** Read every other tick, so a coil's kick, the shortest spike, is never missed. */
	private static final int EVERY = 2;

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
		if (!Overdrive.active(level) || (entity.tickCount + entity.getId()) % EVERY != 0) return;
		if (entity.isSpectator() || !entity.isInWaterOrRain() || Frogs.isFrog(entity)) return;

		int strength = 0;
		BlockPos feet = entity.blockPosition();
		if (level.getChunkSource().getChunkNow(feet.getX() >> 4, feet.getZ() >> 4) == null) return;
		BlockState wet = level.getBlockState(feet);
		// The gas of a bubble column wraps whoever rides it, all but its lowest block.
		boolean riding = wet.is(Blocks.BUBBLE_COLUMN) && level.getBlockState(feet.below()).is(Blocks.BUBBLE_COLUMN);
		if (entity.isInWater() && ConductiveCopper.isWater(wet) && !riding && LiveWater.mayBeLive(level, feet)) strength = ConductiveCopper.signalAt(level, feet);
		if (strength < ConductiveCopper.SHOCKS && entity.onGround()) {
			BlockPos on = entity.getOnPos();
			BlockState under = level.getBlockState(on);
			if (ConductiveCopper.isConductor(under, Direction.UP) && !ConductiveCopper.isWater(under)) strength = ConductiveCopper.signalAt(level, on);
			// Carpet soaked through no longer keeps anyone off the copper under it.
			else if (soaked(level, on, under)) strength = ConductiveCopper.signalAt(level, on.below());
		}
		if (strength < ConductiveCopper.SHOCKS) return;

		DamageSource source = new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(SHOCK));
		entity.hurtServer(level, source, 2);
		level.sendParticles(ParticleTypes.ELECTRIC_SPARK, entity.getX(), entity.getY() + entity.getBbHeight() / 2, entity.getZ(),
			6, entity.getBbWidth() / 2, entity.getBbHeight() / 2, entity.getBbWidth() / 2, 0.1);
	}
}
