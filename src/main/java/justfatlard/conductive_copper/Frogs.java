package justfatlard.conductive_copper;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.frog.Frog;
import net.minecraft.world.phys.Vec3;

/**
 * A frog is a meter: its legs twitch to a current as a frog's on a lab bench did. Sat on live copper
 * it croaks and hops, more often and higher-pitched the stronger the signal, every
 * {@link #FASTEST} ticks at 15 and a little under two seconds at 1. High voltage jolts it at once,
 * leaping higher the stronger the spike. It is never hurt by it.
 */
public final class Frogs {
	private Frogs() {}

	public static final int FASTEST = 10;
	private static final int SLOWEST = 38;

	public static boolean isFrog(LivingEntity entity) {
		return entity instanceof Frog;
	}

	public static void tick(LivingEntity entity) {
		if (!(entity instanceof Frog frog) || !(frog.level() instanceof ServerLevel level) || !frog.onGround()) return;
		// Read every other tick, so a beat lands in the two ticks it is read in.
		int tick = frog.tickCount + frog.getId();
		if (tick % 2 != 0) return;
		BlockPos on = frog.getOnPos();
		if (!ConductiveCopper.isConductor(level.getBlockState(on), Direction.UP)) return;
		int signal = ConductiveCopper.signalAt(level, on);
		if (signal <= 0) return;
		// High voltage is a spike of a few ticks: it jolts the frog at once, and higher, rather than
		// waiting on a pace that tops out at redstone's 15.
		if (signal <= ConductiveCopper.REDSTONE_MAX) {
			int every = SLOWEST - (SLOWEST - FASTEST) * (signal - 1) / 14;
			if (tick % every >= 2) return;
		}

		Vec3 motion = frog.getDeltaMovement();
		frog.setDeltaMovement(motion.x, 0.3 + 0.02 * signal, motion.z);
		frog.needsSync = true;
		level.playSound(null, frog, SoundEvents.FROG_AMBIENT, SoundSource.NEUTRAL, 1.0f, 0.6f + signal / 15f);
	}
}
