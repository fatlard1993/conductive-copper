package justfatlard.conductive_copper;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Warm metal melts the snow and ice touching it, at the pace snow and ice change at all: on the
 * game's random ticks. Snow, a snow block and powder snow go; ice turns to water; packed ice needs
 * hot metal, and softens only to ice. Blue ice does not melt.
 *
 * <p>A block of coal touching hot metal catches fire, which is the price of a carbon resistor.
 *
 * <p>Packed ice, snow blocks, powder snow and coal blocks get no random ticks in the game, so they are given
 * them; each one costs a look at the six blocks around it, and a heat walk only when one is metal.
 */
public final class Thaw {
	private Thaw() {}

	public static boolean ticksForHeat(BlockState state) {
		return state.is(Blocks.PACKED_ICE) || state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.POWDER_SNOW) || state.is(Blocks.COAL_BLOCK);
	}

	/** @return whether the block melted, so the game's own random tick should not run */
	public static boolean randomTick(ServerLevel level, BlockPos pos, BlockState state) {
		Block block = state.getBlock();
		if (block == Blocks.COAL_BLOCK) {
			// Coal touching hot metal catches, on the block above it.
			BlockPos above = pos.above();
			if (Heat.beside(level, pos) >= Heat.HOT && level.getBlockState(above).isAir()) {
				level.setBlockAndUpdate(above, net.minecraft.world.level.block.BaseFireBlock.getState(level, above));
			}
			return false;
		}
		boolean snow = block == Blocks.SNOW || block == Blocks.SNOW_BLOCK || block == Blocks.POWDER_SNOW;
		boolean ice = block == Blocks.ICE || block == Blocks.FROSTED_ICE;
		boolean packed = block == Blocks.PACKED_ICE;
		if (!snow && !ice && !packed) return false;

		int warmth = Heat.beside(level, pos);
		if (warmth < Heat.WARM) return false;

		if (snow) {
			level.removeBlock(pos, false);
		} else if (ice) {
			level.setBlockAndUpdate(pos, level.environmentAttributes().getValue(
				net.minecraft.world.attribute.EnvironmentAttributes.WATER_EVAPORATES, pos)
				? Blocks.AIR.defaultBlockState() : Blocks.WATER.defaultBlockState());
		} else {
			if (warmth < Heat.HOT) return false;
			level.setBlockAndUpdate(pos, Blocks.ICE.defaultBlockState());
		}
		return true;
	}

	/** Whether the weather should leave this column alone: warm metal on top, or touching the water there. */
	public static boolean keepsOffWeather(ServerLevel level, BlockPos top) {
		BlockPos ground = top.below();
		return Heat.at(level, ground) >= Heat.WARM || Heat.beside(level, ground) >= Heat.WARM;
	}
}
