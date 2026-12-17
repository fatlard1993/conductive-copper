package justfatlard.conductive_copper.mixin;

import justfatlard.conductive_copper.Shocks;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public class ShockMixin {
	@Inject(method = "baseTick", at = @At("TAIL"))
	private void conductiveCopper$shock(CallbackInfo ci) {
		Shocks.tick((LivingEntity) (Object) this);
		justfatlard.conductive_copper.Frogs.tick((LivingEntity) (Object) this);
		justfatlard.conductive_copper.Bees.tick((LivingEntity) (Object) this);
	}
}
