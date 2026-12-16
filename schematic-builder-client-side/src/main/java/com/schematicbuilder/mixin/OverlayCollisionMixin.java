package com.schematicbuilder.mixin;

import com.schematicbuilder.client.SchematicOverlay;
import net.minecraft.block.AbstractBlock;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Fake blocks have no local collision, even though they are stored in the client chunk for rendering. */
@Mixin(AbstractBlock.AbstractBlockState.class)
public abstract class OverlayCollisionMixin {
    @Inject(method = "getCollisionShape", at = @At("HEAD"), cancellable = true)
    private void schematicbuilder$removeFakeCollision(
            BlockView world,
            BlockPos pos,
            CallbackInfoReturnable<VoxelShape> cir
    ) {
        if (SchematicOverlay.isOverlayPosition(pos)) {
            cir.setReturnValue(VoxelShapes.empty());
        }
    }
}
