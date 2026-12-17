package justfatlard.conductive_copper;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.LightBlock;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * The carbon arc lamp: a block of coal on each of a capacitor's two lines, facing across one block
 * of air. From half charge the capacitor empties across the gap in a white flash, light 15 for
 * {@link #FLASH} ticks, and charges again for the next: a strobe whose beat is its charging time.
 */
public final class ArcLamps {
	private ArcLamps() {}

	public static final int STRIKES = 8;
	public static final int FLASH = 4;

	private static final Map<Level, Map<BlockPos, Long>> LIT = new WeakHashMap<>();

	/** The air between a coal block in one line and a coal block straight across it in the other, or null. */
	static BlockPos gapBetween(ServerLevel level, Set<BlockPos> one, Set<BlockPos> other) {
		for (BlockPos pos : one) {
			if (!level.getBlockState(pos).is(Blocks.COAL_BLOCK)) continue;
			for (Direction dir : Direction.values()) {
				BlockPos air = pos.relative(dir), far = air.relative(dir);
				if (!other.contains(far) || !ConductiveCopper.loaded(level, air) || !level.getBlockState(far).is(Blocks.COAL_BLOCK)) continue;
				// A flash's light left behind when the world closed mid-flash is the gap still, and goes with the next flash.
				BlockState between = level.getBlockState(air);
				if (between.isAir() || (between.is(Blocks.LIGHT) && !flashing(level, air))) return air;
			}
		}
		return null;
	}

	static void strike(ServerLevel level, BlockPos gap) {
		level.setBlock(gap, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 15), 3);
		LIT.computeIfAbsent(level, l -> new HashMap<>()).put(gap.immutable(), level.getGameTime() + FLASH);
		double x = gap.getX() + 0.5, y = gap.getY() + 0.5, z = gap.getZ() + 0.5;
		level.sendParticles(ParticleTypes.END_ROD, x, y, z, 12, 0.2, 0.2, 0.2, 0.05);
		level.sendParticles(ParticleTypes.ELECTRIC_SPARK, x, y, z, 20, 0.3, 0.3, 0.3, 0.2);
		level.playSound(null, gap, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.BLOCKS, 0.6f, 2.0f);
	}

	public static boolean flashing(Level level, BlockPos pos) {
		Map<BlockPos, Long> here = LIT.get(level);
		return here != null && here.containsKey(pos);
	}

	public static void tick(ServerLevel level) {
		Map<BlockPos, Long> here = LIT.get(level);
		if (here == null || here.isEmpty()) return;
		here.entrySet().removeIf(entry -> {
			if (entry.getValue() > level.getGameTime() || !ConductiveCopper.loaded(level, entry.getKey())) return false;
			if (level.getBlockState(entry.getKey()).is(Blocks.LIGHT)) level.setBlock(entry.getKey(), Blocks.AIR.defaultBlockState(), 3);
			return true;
		});
	}
}
