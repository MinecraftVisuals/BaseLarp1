package com.schematicbuilder.mixin;

import com.schematicbuilder.client.SchematicOverlay;
import net.minecraft.block.BlockState;
import net.minecraft.client.render.chunk.ChunkRendererRegion;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Substitute block states only in the chunk mesher's read-only render view. */
@Mixin(ChunkRendererRegion.class)
public abstract class ChunkRendererRegionMixin {
    @Inject(method = "getBlockState", at = @At("RETURN"), cancellable = true)
    private void schematicbuilder$renderOverlay(BlockPos pos, CallbackInfoReturnable<BlockState> cir) {
        BlockState overlay = SchematicOverlay.stateAt(pos);
        if (overlay != null) cir.setReturnValue(overlay);
    }
}
