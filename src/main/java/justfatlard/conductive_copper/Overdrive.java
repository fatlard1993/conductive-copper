package justfatlard.conductive_copper;

import net.minecraft.world.level.Level;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * When metal may be carrying more than redstone can, up to {@link ConductiveCopper#METAL_MAX}, which
 * only a coil's induced spike puts on a line, a kick or a transformer stepping up, and lightning
 * arcing down one ({@link Surges}). While none is,
 * every walk may stop at {@link ConductiveCopper#REDSTONE_MAX} as it always could, and nothing can
 * shock.
 */
public final class Overdrive {
	private Overdrive() {}

	private static final Map<Level, Long> UNTIL = new WeakHashMap<>();
	/** The latest end of any spike in any level: asked first, with no lock, by every entity's tick. */
	private static volatile long latest = Long.MIN_VALUE;

	/** A spike of this strength begins, lasting this many ticks. */
	public static void spiked(Level level, int strength, int ticks) {
		if (strength <= ConductiveCopper.REDSTONE_MAX) return;
		long end = level.getGameTime() + ticks;
		synchronized (UNTIL) {
			UNTIL.merge(level, end, Math::max);
			if (end > latest) latest = end;
		}
	}

	public static boolean active(Level level) {
		if (level.getGameTime() > latest) return false;
		synchronized (UNTIL) {
			Long end = UNTIL.get(level);
			return end != null && level.getGameTime() <= end;
		}
	}

	/** The strongest a walk can find in this level right now. */
	public static int ceiling(Level level) {
		return active(level) ? ConductiveCopper.METAL_MAX : ConductiveCopper.REDSTONE_MAX;
	}
}
