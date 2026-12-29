package justfatlard.conductive_copper.mixin;

import justfatlard.conductive_copper.Quartz;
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

/** A clock hears that something beside it changed, as a lamp does. */
@Mixin(BlockBehaviour.BlockStateBase.class)
public class QuartzStirredMixin {
	@Inject(method = "handleNeighborChanged", at = @At("HEAD"))
	private void conductiveCopper$stir(Level level, BlockPos pos, Block source, Orientation orientation, boolean movedByPiston, CallbackInfo ci) {
		Quartz.stirred(level, pos, (BlockState) (Object) this);
	}
}
