package justfatlard.conductive_copper.mixin;

import justfatlard.conductive_copper.ConductiveCopper;
import justfatlard.conductive_copper.NetworkWake;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.redstone.Orientation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A conductor told a neighbour changed wakes its whole network.
 *
 * <p>On the state, where every block is told, rather than on {@code BlockBehaviour.neighborChanged},
 * which a block that overrides it without calling up never reaches: a mixed slab does exactly
 * that, so copper built into one never woke its line. A copper bulb wakes its own, in
 * CopperBulbMixin, because it answers the update itself.
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public class CopperBlockMixin {

    @Inject(method = "handleNeighborChanged", at = @At("HEAD"))
    private void onNeighborUpdate(Level world, BlockPos pos, Block sourceBlock, Orientation wireOrientation, boolean notify, CallbackInfo ci) {
        BlockState state = (BlockState) (Object) this;
        if (ConductiveCopper.isConductor(state) && !ConductiveCopper.isCopperBulb(state.getBlock())) {
            NetworkWake.wake(world, pos);
        }
    }
}
