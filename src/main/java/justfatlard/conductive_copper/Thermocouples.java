package justfatlard.conductive_copper;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * A thermocouple, built rather than crafted: a run of iron with copper touching it in two places,
 * the two junctions. Where one junction is warmer than the other, the copper there carries the
 * difference as a signal, up to 15. Two metals meeting at two temperatures make a current, as in a
 * real one; the copper at the colder junction carries nothing of it.
 *
 * <p>A coil's ring is not a junction: it is a wall to everything but its coil, and its coil warms
 * the very iron it rings, so reading it would feed the coil from its own heat.
 *
 * <p>Iron is a poor conductor of heat, so a few blocks of it keep the two ends apart. A dark block
 * in the sun at one junction, the other in the shade, makes a daylight sensor that works by
 * temperature: it rises to noon and falls to dusk as the sun's warmth does.
 *
 * <p>Worked out when asked, from {@link Heat}, and remembered for the rest of the tick. A change of
 * heat wakes every line its metal joins, the junctions' copper with them.
 */
public final class Thermocouples {
	private Thermocouples() {}

	/** How much iron one junction's run takes in. */
	private static final int MAX_RUN = 64;

	private static final Map<BlockPos, Integer> KNOWN = new HashMap<>();
	private static WeakReference<Level> knownLevel = new WeakReference<>(null);
	private static long knownTick = -1;

	static boolean isIron(BlockState state) {
		return Heat.loss(state) == ConductiveCopper.IRON;
	}

	/** The signal this copper carries as a thermocouple's warmer junction, or 0. Server only. */
	public static int at(Level level, BlockPos pos, BlockState state) {
		if (!(level instanceof ServerLevel) || !Cells.isCopper(state) || Coils.of(level, pos) != null) return 0;
		synchronized (KNOWN) {
			if (knownLevel.get() != level || knownTick != level.getGameTime()) {
				KNOWN.clear();
				knownLevel = new WeakReference<>(level);
				knownTick = level.getGameTime();
			}
			Integer known = KNOWN.get(pos);
			if (known != null) return known;
		}
		int signal = work(level, pos);
		synchronized (KNOWN) {
			KNOWN.put(pos.immutable(), signal);
		}
		return signal;
	}

	private static int work(Level level, BlockPos copper) {
		int best = 0;
		Set<BlockPos> seen = new HashSet<>();
		for (Direction dir : Direction.values()) {
			BlockPos junction = copper.relative(dir);
			if (seen.contains(junction) || !ConductiveCopper.loaded(level, junction) || !isIron(level.getBlockState(junction))) continue;

			// The run of iron this junction is on, and the coldest other junction along it.
			int coldest = Integer.MAX_VALUE;
			ArrayDeque<BlockPos> frontier = new ArrayDeque<>();
			Set<BlockPos> run = new HashSet<>();
			run.add(junction);
			frontier.add(junction);
			while (!frontier.isEmpty()) {
				BlockPos iron = frontier.poll();
				for (Direction way : Direction.values()) {
					BlockPos next = iron.relative(way);
					if (next.equals(copper) || run.contains(next) || !ConductiveCopper.loaded(level, next)) continue;
					BlockState beside = level.getBlockState(next);
					if (Cells.isCopper(beside) && Coils.of(level, next) == null) {
						coldest = Math.min(coldest, Heat.at(level, iron));
					} else if (isIron(beside) && run.size() < MAX_RUN) {
						run.add(next);
						frontier.add(next);
					}
				}
			}
			seen.addAll(run);
			if (coldest == Integer.MAX_VALUE) continue;
			best = Math.max(best, Heat.at(level, junction) - coldest);
		}
		return Math.min(15, best);
	}
}
