package justfatlard.conductive_copper;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Water a powered network reaches, as its last wake found it: where a swimmer could be shocked.
 *
 * <p>A cheap first question before the walk a shock needs. While a spike is live every creature
 * in water asks every other tick, and an ocean of fish walking the water around each of them would
 * cost more than the rest of the mod. Being here only means the walk is worth making; a network gone quiet is
 * forgotten at its next wake, and one that ends with no wake at all costs a walk that finds
 * nothing.
 */
public final class LiveWater {
	private LiveWater() {}

	private static final int MAX_REMEMBERED = 1 << 16;
	private static final Map<Level, Set<BlockPos>> LIVE = new WeakHashMap<>();
	private static volatile boolean any = false;

	public static void walked(Level level, Set<BlockPos> water, boolean powered) {
		if (water.isEmpty()) return;
		synchronized (LIVE) {
			if (powered) {
				Set<BlockPos> known = LIVE.computeIfAbsent(level, l -> new HashSet<>());
				if (known.size() + water.size() > MAX_REMEMBERED) known.clear();
				known.addAll(water);
				any = true;
			} else {
				Set<BlockPos> known = LIVE.get(level);
				if (known != null) known.removeAll(water);
			}
		}
	}

	public static boolean mayBeLive(Level level, BlockPos pos) {
		if (!any) return false;
		synchronized (LIVE) {
			Set<BlockPos> known = LIVE.get(level);
			return known != null && known.contains(pos);
		}
	}
}
