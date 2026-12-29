package justfatlard.conductive_copper;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Shuffling across carpet builds a static charge, and the next conductor a player steps onto
 * takes it with a snap: a short pulse into the network, as strong as the charge, one strength for
 * every four blocks walked on carpet, up to fifteen. Off the carpet the charge bleeds away.
 */
public final class StaticCharge {
	private StaticCharge() {}

	private static final double BLOCKS_PER_STRENGTH = 4;
	private static final int BLEEDS_EVERY = 40;

	private static final class Charge {
		double walked;
		double x, z;
		boolean placed;
	}

	private static final Map<UUID, Charge> CHARGES = new HashMap<>();

	public static void tick(ServerLevel level) {
		for (ServerPlayer player : level.players()) {
			Charge charge = CHARGES.computeIfAbsent(player.getUUID(), id -> new Charge());
			double dx = player.getX() - charge.x, dz = player.getZ() - charge.z;
			double moved = charge.placed ? Math.sqrt(dx * dx + dz * dz) : 0;
			charge.x = player.getX();
			charge.z = player.getZ();
			charge.placed = true;

			if (!player.onGround() || player.isSpectator()) continue;
			BlockPos on = player.getOnPos();
			// Somebody fast can be over land still being made, and asking for a block of it holds the server until it is.
			if (level.getChunkSource().getChunkNow(on.getX() >> 4, on.getZ() >> 4) == null) continue;
			BlockState under = level.getBlockState(on);

			if (under.is(BlockTags.WOOL_CARPETS)) {
				// A step, not a teleport: anything further than a sprint in one tick is not walking.
				if (moved < 1) charge.walked = Math.min(15 * BLOCKS_PER_STRENGTH, charge.walked + moved);
				continue;
			}

			int strength = (int) (charge.walked / BLOCKS_PER_STRENGTH);
			if (strength > 0 && ConductiveCopper.isConductor(under, Direction.UP)) {
				charge.walked = 0;
				Pulses.fire(level, on, strength);
				level.sendParticles(ParticleTypes.ELECTRIC_SPARK, player.getX(), on.getY() + 1.05, player.getZ(), 8, 0.2, 0.05, 0.2, 0.2);
				level.playSound(null, on, SoundEvents.COPPER_BULB_TURN_ON, SoundSource.PLAYERS, 0.6f, 2.0f);
				continue;
			}

			if (player.tickCount % BLEEDS_EVERY == 0) charge.walked = Math.max(0, charge.walked - BLOCKS_PER_STRENGTH);
		}
	}

	public static void forget(UUID player) {
		CHARGES.remove(player);
	}
}
