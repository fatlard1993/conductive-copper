package justfatlard.conductive_copper.block;

import justfatlard.conductive_copper.ConductiveCopper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Map;

/**
 * A stalk of carbonized bamboo, placed as it is from the hand: a thin carbon conductor along its
 * length, losing what a block of coal does, touching only what is at its two ends. Out in the air
 * it is only that. Shut it in glass, glass all along its sides and glass or the copper feeding it
 * at its ends, and it is a filament: it glows as bright as the signal reaching it, 0 to 15, where a
 * redstone lamp is only on or off. Fed by a capacitor it fades as the charge does.
 *
 * <p>The lamp is the structure, not the block: the stalk is a material.
 */
public class Filament extends RotatedPillarBlock {
	public static final IntegerProperty GLOW = BlockStateProperties.POWER;
	private static final Map<Direction.Axis, VoxelShape> SHAPES = Shapes.rotateAllAxis(Block.cube(2, 2, 16));

	public Filament(Properties properties) {
		super(properties.lightLevel(state -> state.getValue(GLOW)));
		registerDefaultState(defaultBlockState().setValue(GLOW, 0));
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPES.get(state.getValue(AXIS));
	}

	/** It touches the line only at its two ends. */
	public static boolean conductsOn(BlockState state, Direction face) {
		return face.getAxis() == state.getValue(AXIS);
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		super.createBlockStateDefinition(builder);
		builder.add(GLOW);
	}

	@Override
	protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean movedByPiston) {
		super.onPlace(state, level, pos, old, movedByPiston);
		refresh(state, level, pos);
	}

	@Override
	protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block from, Orientation orientation, boolean movedByPiston) {
		super.neighborChanged(state, level, pos, from, orientation, movedByPiston);
		refresh(state, level, pos);
	}

	/** Brightens or dims to what reaches it, if it is sealed in glass, without telling its neighbours. */
	public static void refresh(BlockState state, Level level, BlockPos pos) {
		if (level.isClientSide()) return;
		int glow = sealed(level, pos) ? Math.min(ConductiveCopper.REDSTONE_MAX, ConductiveCopper.signalAt(level, pos)) : 0;
		if (glow != state.getValue(GLOW)) level.setBlock(pos, state.setValue(GLOW, glow), Block.UPDATE_CLIENTS);
	}

	/** Glass all along its sides, and at each end glass or a conductor that is not water. */
	public static boolean sealed(Level level, BlockPos pos) {
		Direction.Axis axis = level.getBlockState(pos).getValue(AXIS);
		for (Direction dir : Direction.values()) {
			BlockPos next = pos.relative(dir);
			if (!ConductiveCopper.loaded(level, next)) return false;
			BlockState beside = level.getBlockState(next);
			if (beside.is(BlockTags.IMPERMEABLE)) continue;
			if (dir.getAxis() != axis || !ConductiveCopper.isConductor(beside) || ConductiveCopper.isWater(beside)) return false;
		}
		return true;
	}
}
