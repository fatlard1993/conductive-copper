package justfatlard.conductive_copper.mixin;

import justfatlard.conductive_copper.WarmFloors;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public class WarmFloorMixin {
	@Inject(method = "baseTick", at = @At("TAIL"))
	private void conductiveCopper$warmFloor(CallbackInfo ci) {
		WarmFloors.tick((LivingEntity) (Object) this);
	}
}
