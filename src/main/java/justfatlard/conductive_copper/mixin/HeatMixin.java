package justfatlard.conductive_copper.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import justfatlard.conductive_copper.Thaw;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Snow and ice touching warm metal melt on their random ticks, and the kinds that have none are given them. */
@Mixin(BlockBehaviour.BlockStateBase.class)
public class HeatMixin {

	@ModifyReturnValue(method = "isRandomlyTicking", at = @At("RETURN"))
	private boolean conductiveCopper$ticksForHeat(boolean ticks) {
		return ticks || Thaw.ticksForHeat((BlockState) (Object) this);
	}

	@Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
	private void conductiveCopper$thaw(ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
		if (Thaw.randomTick(level, pos, (BlockState) (Object) this)) ci.cancel();
	}
}
