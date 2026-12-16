package com.schematicbuilder.mixin;

import com.schematicbuilder.client.SchematicOverlay;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.BlockUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.ChunkDeltaUpdateS2CPacket;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayNetworkHandler.class)
public abstract class OverlayNetworkMixin {
    @Inject(method = "onBlockUpdate", at = @At("TAIL"))
    private void schematicbuilder$restoreAfterBlockUpdate(
            BlockUpdateS2CPacket packet,
            CallbackInfo ci
    ) {
        SchematicOverlay.onServerBlockUpdate(packet.getPos());
    }

    @Inject(method = "onChunkDeltaUpdate", at = @At("TAIL"))
    private void schematicbuilder$restoreAfterChunkDelta(
            ChunkDeltaUpdateS2CPacket packet,
            CallbackInfo ci
    ) {
        packet.visitUpdates((BlockPos pos, net.minecraft.block.BlockState state) ->
                SchematicOverlay.onServerBlockUpdate(pos));
    }
}
