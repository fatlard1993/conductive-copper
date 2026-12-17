package justfatlard.conductive_copper.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Where the game would land a strike aimed near a place: a lightning rod in range, or a creature under open sky there. */
@Mixin(ServerLevel.class)
public interface LightningTargets {
	@Invoker("findLightningTargetAround")
	BlockPos conductiveCopper$findLightningTargetAround(BlockPos pos);
}
