package justfatlard.conductive_copper.mixin;

import justfatlard.conductive_copper.QuietNetworks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tells QuietNetworks about block changes on the server, through the call every change makes
 * whatever the block. A change made with UPDATE_SKIP_ON_PLACE, as structure templates do, skips
 * it; QuietNetworks.stillQuiet looks beside the updated block for a source that came that way.
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public class CopperPlacementMixin {

    @Inject(method = "onPlace", at = @At("HEAD"))
    private void onBlockChanged(Level world, BlockPos pos, BlockState oldState, boolean movedByPiston, CallbackInfo ci) {
        QuietNetworks.changed(world, (BlockState)(Object)this, oldState);
        justfatlard.conductive_copper.Quench.placed(world, pos, (BlockState)(Object)this);
        justfatlard.conductive_copper.HeatChanges.placed(world, pos, (BlockState)(Object)this, oldState);
        justfatlard.conductive_copper.Capacitors.placed(world, pos, (BlockState)(Object)this, oldState);
        justfatlard.conductive_copper.Cells.placed(world, pos, (BlockState)(Object)this, oldState);
        justfatlard.conductive_copper.Coils.placed(world, pos, (BlockState)(Object)this, oldState);
        justfatlard.conductive_copper.Thermostats.placed(world, pos, (BlockState)(Object)this, oldState);
        justfatlard.conductive_copper.QuartzGates.placed(world, pos, (BlockState)(Object)this, oldState);
        justfatlard.conductive_copper.Quartz.placed(world, pos, (BlockState)(Object)this, oldState, movedByPiston);
        justfatlard.conductive_copper.integration.Miniatures.placed(world, pos, (BlockState)(Object)this, oldState);
    }
}
