package justfatlard.conductive_copper;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.HashSet;
import java.util.Set;

/**
 * A copper bulb touching copper reading its power the way vanilla's would, with copper-conducted
 * power counted: LIT toggles on the rising edge, POWERED follows the signal.
 *
 * <p>A network wake asks its bulbs through here rather than through {@code neighborChanged},
 * because a bulb told a neighbour changed wakes its network, and a network waking its bulbs that
 * way woke itself again without end.
 */
public final class CopperBulbs {
    private CopperBulbs() {}

    // Per position, so one bulb toggling doesn't suppress another's answer
    private static final ThreadLocal<Set<BlockPos>> ANSWERING = ThreadLocal.withInitial(HashSet::new);

    /** @return whether the bulb touches copper and was answered here; if not, vanilla's own handling should run */
    public static boolean answer(Level world, BlockPos pos) {
        boolean touchesCopper = false;
        for (Direction direction : Direction.values()) {
            BlockPos beside = pos.relative(direction);
            if (ConductiveCopper.loaded(world, beside) && ConductiveCopper.isConductor(world.getBlockState(beside), direction.getOpposite())) {
                touchesCopper = true;
                break;
            }
        }
        if (!touchesCopper) return false;

        Set<BlockPos> answering = ANSWERING.get();
        if (!answering.add(pos)) return true;

        try {
            BlockState state = world.getBlockState(pos);
            boolean powered = state.getValue(BlockStateProperties.POWERED);
            boolean lit = state.getValue(BlockStateProperties.LIT);
            // With the emission mixin active, vanilla's power query includes copper-conducted power
            boolean shouldBePowered = world.hasNeighborSignal(pos);

            if (shouldBePowered && !powered) {
                world.setBlock(pos, state.setValue(BlockStateProperties.POWERED, true).setValue(BlockStateProperties.LIT, !lit), Block.UPDATE_ALL);
                world.playSound(null, pos, lit ? SoundEvents.COPPER_BULB_TURN_OFF : SoundEvents.COPPER_BULB_TURN_ON, SoundSource.BLOCKS, 1.0F, 1.0F);
            } else if (!shouldBePowered && powered) {
                world.setBlock(pos, state.setValue(BlockStateProperties.POWERED, false), Block.UPDATE_ALL);
            }
            return true;
        } finally {
            answering.remove(pos);
        }
    }
}
