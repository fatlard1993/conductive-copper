package justfatlard.conductive_copper.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import justfatlard.conductive_copper.BubbleColumns;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BubbleColumnBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** A bubble column stands on live metal as it stands on soul sand. */
@Mixin(BubbleColumnBlock.class)
public class BubbleColumnMixin {

	@ModifyReturnValue(method = "canSurvive", at = @At("RETURN"))
	private boolean conductiveCopper$standsOnLiveMetal(boolean survives, BlockState state, LevelReader level, BlockPos pos) {
		return survives || BubbleColumns.drivesColumn(level, pos.below());
	}

	@ModifyVariable(
		method = "updateColumn(Lnet/minecraft/world/level/block/Block;Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/state/BlockState;)V",
		at = @At("HEAD"), argsOnly = true, ordinal = 1)
	private static BlockState conductiveCopper$liveMetalIsSoulSand(BlockState below, Block block, LevelAccessor level, BlockPos pos,
			BlockState current, BlockState belowArg) {
		return BubbleColumns.footing(level, pos, below);
	}
}
