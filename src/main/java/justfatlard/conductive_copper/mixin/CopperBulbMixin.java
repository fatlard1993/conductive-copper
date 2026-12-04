package justfatlard.conductive_copper.mixin;

import justfatlard.conductive_copper.CopperBulbs;
import justfatlard.conductive_copper.NetworkWake;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CopperBulbBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.redstone.Orientation;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A copper bulb touching copper reads copper-conducted power, and wakes its network as every other conductor does. */
@Mixin(CopperBulbBlock.class)
public class CopperBulbMixin {

    @Inject(method = "neighborChanged", at = @At("HEAD"), cancellable = true)
    private void onCopperPowerChange(BlockState state, Level world, BlockPos pos,
            Block sourceBlock, @Nullable Orientation wireOrientation, boolean notify, CallbackInfo ci) {
        if (world.isClientSide()) {
            return;
        }

        // The bulb answers neighborChanged itself, so the wake every other conductor gets is given here.
        NetworkWake.wake(world, pos);

        if (CopperBulbs.answer(world, pos)) {
            ci.cancel();
        }
    }
}
