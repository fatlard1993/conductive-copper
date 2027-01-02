package justfatlard.conductive_copper;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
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
		return signal(level, pos) > 0;
	}

	/** While a line is being gone over: how strongly each block of it found so far is reached, 0 for not at all. */
	private record Going(Set<BlockPos> line, Map<BlockPos, Integer> known) {}

	private static final ThreadLocal<Going> GOING = new ThreadLocal<>();

	private static int signal(Level level, BlockPos pos) {
		Going going = GOING.get();
		if (going == null || !going.line.contains(pos)) return ConductiveCopper.signalAt(level, pos);

		Integer known = going.known.get(pos);
		if (known != null) return known;
		int signal = ConductiveCopper.signalAt(level, pos);
		if (signal > 0) ConductiveCopper.spread(level, pos, signal, going.line, going.known);
		else going.known.put(pos.immutable(), 0);
		return signal;
	}

	/**
	 * A line may have come on or gone off: raise or settle the columns over its metal.
	 *
	 * @param fed whether anything giving it a signal was found. With nothing, no new column rises: what feeds it
	 *     from further off than one walk reaches raises them when it comes on, in a walk of its own.
	 * @param whole whether this is all of the line. On one too big to see, each block is asked for itself: what
	 *     one block's reach told another would turn on which end the walk came from, and the bubbles with it.
	 */
	public static void refresh(Level level, Set<BlockPos> line, boolean fed, boolean whole) {
		if (whole) GOING.set(new Going(line, new HashMap<>()));
		try {
			for (BlockPos pos : line) {
				BlockPos above = pos.above();
				if (!ConductiveCopper.loaded(level, above)) continue;
				BlockState water = level.getBlockState(above);
				boolean column = water.is(Blocks.BUBBLE_COLUMN);
				if (!column && !(fed && water.is(Blocks.WATER) && water.getFluidState().isSource())) continue;
				BlockState metal = level.getBlockState(pos);
				if (ConductiveCopper.isWater(metal)) continue;
				BubbleColumnBlock.updateColumn(Blocks.BUBBLE_COLUMN, level, above, water, metal);
			}
		} finally {
			GOING.remove();
		}
	}

	/** What the column's foot counts as: soul sand while the metal is live. */
	public static BlockState footing(LevelReader reader, BlockPos column, BlockState below) {
		return drivesColumn(reader, column.below()) ? Blocks.SOUL_SAND.defaultBlockState() : below;
	}
}
