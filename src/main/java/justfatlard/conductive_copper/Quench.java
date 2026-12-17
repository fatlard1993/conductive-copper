package justfatlard.conductive_copper;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Water poured onto hot metal boils off in a cloud of steam and quenches the block under it: for
 * half a minute that block is cold metal, carrying no heat through it, so a line fed by lava can
 * be cut at a chosen block. Any water does it, a bucket's, a spigot's or a flood's.
 */
public final class Quench {
	private Quench() {}

	public static final int LENGTH = 600;

	private static final Map<Level, Map<BlockPos, Long>> QUENCHED = new WeakHashMap<>();
	private static final Map<Level, List<BlockPos>> POURED = new WeakHashMap<>();
	private static volatile boolean any = false;

	/** A block was just placed: if it is water standing on hot metal, it boils at the end of the tick. */
	public static void placed(Level level, BlockPos pos, BlockState state) {
		if (level.isClientSide() || !ConductiveCopper.isWater(state) || !state.getFluidState().isSource()) return;
		if (!Heat.carries(level.getBlockState(pos.below()))) return;
		synchronized (POURED) {
			POURED.computeIfAbsent(level, l -> new ArrayList<>()).add(pos.immutable());
		}
	}

	public static boolean isQuenched(Level level, BlockPos pos) {
		if (!any) return false;
		synchronized (QUENCHED) {
			Map<BlockPos, Long> here = QUENCHED.get(level);
			if (here == null) return false;
			Long until = here.get(pos);
			return until != null && until > level.getGameTime();
		}
	}

	public static void tick(ServerLevel level) {
		List<BlockPos> poured;
		synchronized (POURED) {
			poured = POURED.remove(level);
		}
		if (poured != null) {
			for (BlockPos water : poured) boil(level, water);
		}
		if (!any) return;
		List<BlockPos> warmed = new ArrayList<>();
		synchronized (QUENCHED) {
			Map<BlockPos, Long> here = QUENCHED.get(level);
			if (here != null) {
				here.entrySet().removeIf(entry -> {
					if (entry.getValue() > level.getGameTime()) return false;
					warmed.add(entry.getKey());
					return true;
				});
			}
		}
		for (BlockPos metal : warmed) HeatChanges.changed(level, metal);
	}

	private static void boil(ServerLevel level, BlockPos water) {
		BlockState state = level.getBlockState(water);
		BlockPos metal = water.below();
		if (!ConductiveCopper.isWater(state) || !state.getFluidState().isSource()) return;
		if (Heat.at(level, metal) < Heat.HOT) return;

		level.setBlockAndUpdate(water, Blocks.AIR.defaultBlockState());
		level.sendParticles(ParticleTypes.CLOUD, water.getX() + 0.5, water.getY() + 0.2, water.getZ() + 0.5, 12, 0.3, 0.1, 0.3, 0.05);
		level.playSound(null, water, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 0.8f, 1.2f);
		synchronized (QUENCHED) {
			QUENCHED.computeIfAbsent(level, l -> new HashMap<>()).put(metal.immutable(), level.getGameTime() + LENGTH);
			any = true;
		}
		HeatChanges.changed(level, metal);
	}
}
