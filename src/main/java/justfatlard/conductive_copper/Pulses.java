package justfatlard.conductive_copper;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * A short signal put into a conductor by something that is not a redstone component, such as a
 * static spark or quartz squeezed underfoot. It lasts a few ticks, as a button's press is short, and the network wakes when it
 * starts and again when it ends.
 */
public final class Pulses {
	private Pulses() {}

	/** Two redstone ticks: long enough for anything downstream to see. */
	public static final int LENGTH = 4;

	private record Pulse(int strength, long until) {}

	private static final Map<Level, Map<BlockPos, Pulse>> LIVE = new WeakHashMap<>();
	private static volatile boolean any = false;

	public static void fire(ServerLevel level, BlockPos pos, int strength) {
		synchronized (LIVE) {
			LIVE.computeIfAbsent(level, l -> new HashMap<>())
				.merge(pos.immutable(), new Pulse(strength, level.getGameTime() + LENGTH),
					(old, now) -> old.strength() >= now.strength() ? old : now);
			any = true;
		}
		// A pulse is a source appearing where none was: a network known to be quiet is not any more.
		QuietNetworks.forget(level);
		NetworkWake.wake(level, pos);
	}

	/** The pulse a conductor is carrying of its own, or 0. */
	public static int at(Level level, BlockPos pos) {
		if (!any) return 0;
		synchronized (LIVE) {
			Map<BlockPos, Pulse> here = LIVE.get(level);
			if (here == null) return 0;
			Pulse pulse = here.get(pos);
			return pulse == null ? 0 : pulse.strength();
		}
	}

	public static void tick(ServerLevel level) {
		if (!any) return;
		java.util.List<BlockPos> ended = new java.util.ArrayList<>();
		synchronized (LIVE) {
			Map<BlockPos, Pulse> here = LIVE.get(level);
			if (here == null) return;
			long now = level.getGameTime();
			for (Iterator<Map.Entry<BlockPos, Pulse>> it = here.entrySet().iterator(); it.hasNext(); ) {
				Map.Entry<BlockPos, Pulse> entry = it.next();
				if (entry.getValue().until() <= now) {
					ended.add(entry.getKey());
					it.remove();
				}
			}
		}
		for (BlockPos pos : ended) {
			// Whatever the pulse's start left remembered about its network is out of date now.
			QuietNetworks.forget(level);
			NetworkWake.wake(level, pos);
		}
	}
}
