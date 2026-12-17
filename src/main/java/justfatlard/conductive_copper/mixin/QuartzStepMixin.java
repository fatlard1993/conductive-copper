package justfatlard.conductive_copper.mixin;

import justfatlard.conductive_copper.Quartz;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Stepping on quartz squeezes it. */
@Mixin(Block.class)
public class QuartzStepMixin {
	@Inject(method = "stepOn", at = @At("HEAD"))
	private void conductiveCopper$squeeze(Level level, BlockPos pos, BlockState state, Entity entity, CallbackInfo ci) {
		Quartz.steppedOn(level, pos, state, entity);
	}
}
