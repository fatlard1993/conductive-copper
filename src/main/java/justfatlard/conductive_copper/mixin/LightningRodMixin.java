package justfatlard.conductive_copper.mixin;

import justfatlard.conductive_copper.Surges;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LightningRodBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lightning striking a rod sends a surge down the copper it is joined to. */
@Mixin(LightningRodBlock.class)
public class LightningRodMixin {
	@Inject(method = "onLightningStrike", at = @At("TAIL"))
	private void conductiveCopper$surge(BlockState state, Level level, BlockPos pos, CallbackInfo ci) {
		if (level instanceof ServerLevel server) Surges.strike(server, pos);
	}
}
