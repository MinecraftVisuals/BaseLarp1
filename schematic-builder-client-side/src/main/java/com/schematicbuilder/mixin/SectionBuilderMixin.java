package com.schematicbuilder.mixin;

import com.schematicbuilder.client.SchematicOverlay;
import net.minecraft.block.BlockState;
import net.minecraft.client.render.chunk.ChunkRendererRegion;
import net.minecraft.client.render.chunk.SectionBuilder;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Supplies fake states at the point vanilla compiles a chunk section. */
@Mixin(SectionBuilder.class)
public abstract class SectionBuilderMixin {
    @Redirect(
            method = "build",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/render/chunk/ChunkRendererRegion;getBlockState(Lnet/minecraft/util/math/BlockPos;)Lnet/minecraft/block/BlockState;"
            ),
            require = 1
    )
    private BlockState schematicbuilder$useFakeState(
            ChunkRendererRegion region,
            BlockPos pos
    ) {
        BlockState overlay = SchematicOverlay.stateAt(pos);
        return overlay != null ? overlay : region.getBlockState(pos);
    }
}
