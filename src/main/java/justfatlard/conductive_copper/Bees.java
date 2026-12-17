package justfatlard.conductive_copper;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.bee.Bee;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Bees sense electric fields, as real bees sense the faint charge around a flower. Weakly charged
 * copper, below {@link #STRONG}, draws a bee within {@link #REACH} blocks to hover over it, as a
 * flower's field would; strongly charged copper drives it off. Copper can lead bees to a hive, or
 * keep them from a doorway, with no fence. An angry bee pays no heed.
 */
public final class Bees {
	private Bees() {}

	public static final int REACH = 5;
	public static final int STRONG = 8;
	private static final int LOOK = 10;
	private static final double PULL = 0.03, PUSH = 0.05;
	/** How many conductors one look reads, nearest first: each is a walk of its line. */
	private static final int READS = 16;

	/** What a bee last found: the copper, and whether it pushes; null for nothing in reach. */
	private record Field(BlockPos copper, boolean strong) {}

	private static final Map<Bee, Field> FIELDS = new WeakHashMap<>();

	/** Signals read in this look's window, shared by every bee looking in it. */
	private static final Map<BlockPos, Integer> READ = new java.util.HashMap<>();
	private static java.lang.ref.WeakReference<ServerLevel> readLevel = new java.lang.ref.WeakReference<>(null);
	private static long readWindow = -1;

	private static int signal(ServerLevel level, BlockPos pos) {
		synchronized (READ) {
			long window = level.getGameTime() / LOOK;
			if (readLevel.get() != level || readWindow != window) {
				READ.clear();
				readLevel = new java.lang.ref.WeakReference<>(level);
				readWindow = window;
			}
			Integer known = READ.get(pos);
			if (known != null) return known;
		}
		int signal = ConductiveCopper.signalAt(level, pos);
		synchronized (READ) {
			READ.put(pos.immutable(), signal);
		}
		return signal;
	}

	public static void tick(LivingEntity entity) {
		if (!(entity instanceof Bee bee) || !(bee.level() instanceof ServerLevel level) || bee.isAngry()) return;
		Field field;
		if ((bee.tickCount + bee.getId()) % LOOK == 0) {
			field = look(level, bee.blockPosition());
			synchronized (FIELDS) {
				if (field == null) FIELDS.remove(bee);
				else FIELDS.put(bee, field);
			}
		} else {
			synchronized (FIELDS) {
				field = FIELDS.get(bee);
			}
		}
		if (field == null) return;

		Vec3 over = Vec3.atBottomCenterOf(field.copper().above()).add(0, 0.5, 0);
		Vec3 toward = over.subtract(bee.position());
		double distance = toward.length();
		if (distance > REACH + 1.5) return;
		Vec3 nudge;
		if (field.strong()) {
			// Away, level with the ground: a bee driven up over a wall is not driven off.
			Vec3 away = new Vec3(-toward.x, 0, -toward.z);
			if (away.lengthSqr() < 1.0e-4) away = new Vec3(1, 0, 0);
			nudge = away.normalize().scale(PUSH);
		} else {
			if (distance < 1.0) return;
			nudge = toward.normalize().scale(PULL);
		}
		bee.setDeltaMovement(bee.getDeltaMovement().add(nudge));
		bee.needsSync = true;
	}

	/** The copper that rules this bee: of the nearest few conductors, the nearest strongly charged, else the nearest weakly charged. */
	private static Field look(ServerLevel level, BlockPos at) {
		BlockPos weak = null, strong = null;
		double weakest = Double.MAX_VALUE, strongest = Double.MAX_VALUE;
		int reads = 0;
		for (BlockPos pos : BlockPos.withinBoxByManhattanDistance(at, REACH, REACH, REACH)) {
			if (!ConductiveCopper.loaded(level, pos)) continue;
			var state = level.getBlockState(pos);
			if (!ConductiveCopper.isConductor(state) || ConductiveCopper.isWater(state)) continue;
			if (++reads > READS) break;
			int signal = signal(level, pos);
			if (signal <= 0) continue;
			double d = pos.distSqr(at);
			if (signal >= STRONG && d < strongest) {
				strongest = d;
				strong = pos.immutable();
			} else if (signal < STRONG && d < weakest) {
				weakest = d;
				weak = pos.immutable();
			}
		}
		if (strong != null) return new Field(strong, true);
		return weak == null ? null : new Field(weak, false);
	}
}
