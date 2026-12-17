package justfatlard.conductive_copper;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BubbleColumnBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Powered metal under water splits it, and the gas rises: a bubble column pushing up, as soul
 * sand makes, for as long as the metal carries a signal. Switched off, the column goes back to
 * water.
 */
public final class BubbleColumns {
	private BubbleColumns() {}

	/** Whether the block at {@code pos} is metal carrying a signal up into the water over it. */
	public static boolean drivesColumn(LevelReader reader, BlockPos pos) {
		if (!(reader instanceof Level level) || level.isClientSide()) return false;
		if (!ConductiveCopper.loaded(level, pos)) return false;
		BlockState state = level.getBlockState(pos);
		if (ConductiveCopper.isWater(state) || !ConductiveCopper.isConductor(state, Direction.UP)) return false;
		return ConductiveCopper.signalAt(level, pos) > 0;
	}

	/** The metal at {@code pos} may have come on or gone off: raise or settle the column over it. */
	public static void refresh(Level level, BlockPos pos, BlockState metal) {
		BlockPos above = pos.above();
		if (!ConductiveCopper.loaded(level, above)) return;
		BlockState water = level.getBlockState(above);
		boolean column = water.is(Blocks.BUBBLE_COLUMN);
		if (!column && !(water.is(Blocks.WATER) && water.getFluidState().isSource())) return;
		BubbleColumnBlock.updateColumn(Blocks.BUBBLE_COLUMN, level, above, water, metal);
	}

	/** What the column's foot counts as: soul sand while the metal is live. */
	public static BlockState footing(LevelReader reader, BlockPos column, BlockState below) {
		return drivesColumn(reader, column.below()) ? Blocks.SOUL_SAND.defaultBlockState() : below;
	}
}
