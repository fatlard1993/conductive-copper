package justfatlard.conductive_copper;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * The sun coming up or going down, or rain starting or stopping, changes how warm a dark block
 * keeps the metal touching it, and with it what that metal costs a signal. No block changes, so no
 * neighbour update tells the line. So the metal a heat pass finds touching a dark block is
 * remembered, and when the sky changes each of those lines is woken.
 */
public final class Sun {
	private Sun() {}

	private static final int MAX_REMEMBERED = 1024;
	private static final int CHECK = 20;

	private static final Map<Level, Set<BlockPos>> BESIDE_DARK = new WeakHashMap<>();
	private static final Map<Level, Boolean> SUNNY = new WeakHashMap<>();

	static void besideDark(Level level, BlockPos metal) {
		if (!(level instanceof ServerLevel)) return;
		synchronized (BESIDE_DARK) {
			Set<BlockPos> known = BESIDE_DARK.computeIfAbsent(level, l -> new HashSet<>());
			if (known.size() >= MAX_REMEMBERED) known.clear();
			known.add(metal.immutable());
		}
	}

	public static boolean sunny(Level level) {
		return level.isBrightOutside() && !level.isRaining();
	}

	public static void tick(ServerLevel level) {
		if (level.getGameTime() % CHECK != 0) return;
		boolean now = sunny(level);
		Boolean before = SUNNY.put(level, now);
		if (before == null || before == now) return;

		List<BlockPos> metal;
		synchronized (BESIDE_DARK) {
			Set<BlockPos> known = BESIDE_DARK.get(level);
			if (known == null) return;
			known.removeIf(pos -> ConductiveCopper.loaded(level, pos) && !Heat.carries(level.getBlockState(pos)));
			metal = new ArrayList<>(known);
		}
		for (BlockPos pos : metal) {
			if (ConductiveCopper.loaded(level, pos)) HeatChanges.changed(level, pos);
		}
	}
}
