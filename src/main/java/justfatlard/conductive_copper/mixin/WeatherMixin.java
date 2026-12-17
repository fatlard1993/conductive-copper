package justfatlard.conductive_copper.mixin;

import justfatlard.conductive_copper.Thaw;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Snow does not settle on warm metal, and water touching it does not freeze over. */
@Mixin(ServerLevel.class)
public class WeatherMixin {

	@Inject(method = "tickPrecipitation", at = @At("HEAD"), cancellable = true)
	private void conductiveCopper$warmGround(BlockPos pos, CallbackInfo ci) {
		ServerLevel level = (ServerLevel) (Object) this;
		BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, pos);
		if (Thaw.keepsOffWeather(level, top)) ci.cancel();
	}
}
