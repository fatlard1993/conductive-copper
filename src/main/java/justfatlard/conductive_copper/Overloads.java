package justfatlard.conductive_copper;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * A surge with nowhere to go but through the line heats the metal it crosses for {@link #LENGTH}
 * ticks, by its strength: a full one leaves every block of it {@link #HEAT}, hot enough to burn what
 * stands on it and to set wool and carpet touching it alight, and one under {@link #BURNS} only warms
 * it. A fuse that blows spares the line this, as a ground or a spark gap does.
 */
public final class Overloads {
	private Overloads() {}

	public static final int HEAT = Heat.HOT + 2;
	public static final int LENGTH = 400;
	/** The least surge strength that leaves the line Hot. */
	public static final int BURNS = (Heat.HOT * 15 + HEAT - 1) / HEAT;

	private record Hot(long until, int heat) {}

	private static final Map<Level, Map<BlockPos, Hot>> HOT = new WeakHashMap<>();
	private static volatile boolean any = false;

	public static void overload(ServerLevel level, Set<BlockPos> line, int strength) {
		int heat = HEAT * Math.clamp(strength, 0, 15) / 15;
		if (heat <= 0) return;
		List<BlockPos> metal = new ArrayList<>();
		synchronized (HOT) {
			Map<BlockPos, Hot> here = HOT.computeIfAbsent(level, l -> new HashMap<>());
			Hot fresh = new Hot(level.getGameTime() + LENGTH, heat);
			for (BlockPos pos : line) {
				if (!Heat.carries(level.getBlockState(pos))) continue;
				// A weaker surge does not cool a line a stronger one left hot.
				here.merge(pos.immutable(), fresh, (old, now) -> old.until() > level.getGameTime() && old.heat() > now.heat() ? old : now);
				metal.add(pos);
			}
			any = true;
		}
		for (BlockPos pos : metal) HeatChanges.changed(level, pos);
	}

	/** Heat left in these blocks of metal for this many ticks, by block; a weaker heat never cools a hotter one. */
	public static void warm(ServerLevel level, Map<BlockPos, Integer> heats, int ticks) {
		synchronized (HOT) {
			Map<BlockPos, Hot> here = HOT.computeIfAbsent(level, l -> new HashMap<>());
			long until = level.getGameTime() + ticks;
			heats.forEach((pos, heat) -> here.merge(pos.immutable(), new Hot(until, heat),
				(old, now) -> old.until() > level.getGameTime() && old.heat() > now.heat() ? old : now));
			any = true;
		}
		for (BlockPos pos : heats.keySet()) HeatChanges.changed(level, pos);
	}

	/** The heat an overload leaves in this block, or 0. */
	public static int at(Level level, BlockPos pos) {
		if (!any) return 0;
		synchronized (HOT) {
			Map<BlockPos, Hot> here = HOT.get(level);
			if (here == null) return 0;
			Hot hot = here.get(pos);
			return hot != null && hot.until() > level.getGameTime() ? hot.heat() : 0;
		}
	}

	/** Forgets the heat left in every block inside {@code box}, for metal taken away with its place wanted clean. */
	public static void forget(Level level, net.minecraft.world.phys.AABB box) {
		if (!any) return;
		synchronized (HOT) {
			Map<BlockPos, Hot> here = HOT.get(level);
			if (here != null) here.keySet().removeIf(pos -> box.contains(net.minecraft.world.phys.Vec3.atCenterOf(pos)));
		}
		Heat.forgetCached();
	}

	public static void tick(ServerLevel level) {
		if (!any) return;
		List<BlockPos> cooled = new ArrayList<>();
		synchronized (HOT) {
			Map<BlockPos, Hot> here = HOT.get(level);
			if (here == null) return;
			here.entrySet().removeIf(entry -> {
				if (entry.getValue().until() > level.getGameTime()) return false;
				cooled.add(entry.getKey());
				return true;
			});
		}
		for (BlockPos pos : cooled) HeatChanges.changed(level, pos);
	}
}
