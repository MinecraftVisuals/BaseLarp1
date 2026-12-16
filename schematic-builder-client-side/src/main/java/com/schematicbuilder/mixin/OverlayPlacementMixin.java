package com.schematicbuilder.mixin;

import com.schematicbuilder.client.SchematicOverlay;
import net.minecraft.block.AbstractBlock;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lets client placement target the real block space behind a fake schematic block. */
@Mixin(AbstractBlock.AbstractBlockState.class)
public abstract class OverlayPlacementMixin {
    @Inject(method = "canReplace", at = @At("HEAD"), cancellable = true)
    private void schematicbuilder$allowReplacingFakeBlock(
            ItemPlacementContext context,
            CallbackInfoReturnable<Boolean> cir
    ) {
        if (!context.getWorld().isClient()) {
            return;
        }

        BlockHitResult hit = ((ItemUsageContextAccessor) (Object) context)
                .schematicbuilder$getHitResult();
        BlockPos hitPos = hit.getBlockPos();

        if (SchematicOverlay.isOverlayPosition(hitPos)) {
            cir.setReturnValue(true);
        }
    }
}
