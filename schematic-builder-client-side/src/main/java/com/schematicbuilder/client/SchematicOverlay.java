package com.schematicbuilder.client;

import com.schematicbuilder.litematic.Schematic;
import net.minecraft.block.BlockState;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** A render-only view of a schematic. It never writes to ClientWorld or sends packets. */
public final class SchematicOverlay {
    private record RenderRegion(Schematic.Region source, BlockState[] palette) {}

    private static volatile List<RenderRegion> regions = List.of();
    private static volatile boolean enabled;
    private static volatile boolean includeAir;
    private static volatile int originX, originY, originZ, rotation;
    private static volatile int schematicWidth, schematicDepth;
    private static volatile int minX, minY, minZ, maxX, maxY, maxZ;

    private SchematicOverlay() {}

    public static boolean isEnabled() { return enabled; }
    public static boolean isLoaded() { return !regions.isEmpty(); }
    public static boolean includesAir() { return includeAir; }

    public static void load(Schematic schematic, BlockPos origin, int rotation, boolean includeAir) {
        List<RenderRegion> parsed = new ArrayList<>();
        BlockRotation blockRotation = switch (rotation & 3) {
            case 1 -> BlockRotation.CLOCKWISE_90;
            case 2 -> BlockRotation.CLOCKWISE_180;
            case 3 -> BlockRotation.COUNTERCLOCKWISE_90;
            default -> BlockRotation.NONE;
        };
        for (Schematic.Region region : schematic.regions) {
            BlockState[] palette = new BlockState[region.palette.length];
            for (int i = 0; i < palette.length; i++) {
                Schematic.PaletteEntry entry = region.palette[i];
                Identifier id = Identifier.tryParse(entry.name());
                BlockState state = id == null ? null : Registries.BLOCK.getOrEmpty(id).map(b -> b.getDefaultState()).orElse(null);
                if (state != null) {
                    for (var propertyEntry : entry.properties().entrySet()) {
                        state = applyProperty(state, propertyEntry.getKey(), propertyEntry.getValue()).orElse(state);
                    }
                    if (blockRotation != BlockRotation.NONE) state = state.rotate(blockRotation);
                    palette[i] = state;
                }
            }
            parsed.add(new RenderRegion(region, palette));
        }
        SchematicOverlay.originX = origin.getX();
        SchematicOverlay.originY = origin.getY();
        SchematicOverlay.originZ = origin.getZ();
        SchematicOverlay.rotation = rotation & 3;
        schematicWidth = schematic.sizeX;
        schematicDepth = schematic.sizeZ;
        SchematicOverlay.includeAir = includeAir;
        int width = (rotation & 1) == 0 ? schematic.sizeX : schematic.sizeZ;
        int depth = (rotation & 1) == 0 ? schematic.sizeZ : schematic.sizeX;
        minX = origin.getX(); minY = origin.getY(); minZ = origin.getZ();
        maxX = minX + width - 1; maxY = minY + schematic.sizeY - 1; maxZ = minZ + depth - 1;
        regions = List.copyOf(parsed);
        enabled = true;
        refreshChunks();
    }

    public static void toggle() {
        if (regions.isEmpty()) return;
        enabled = !enabled;
        refreshChunks();
    }

    public static void clear() {
        enabled = false;
        regions = List.of();
        refreshChunks();
    }

    /** Called only by the chunk mesher's BlockRenderView. Collision and interaction read ClientWorld directly. */
    public static BlockState stateAt(BlockPos worldPos) {
        if (!enabled || worldPos.getX() < minX || worldPos.getX() > maxX || worldPos.getY() < minY || worldPos.getY() > maxY || worldPos.getZ() < minZ || worldPos.getZ() > maxZ) return null;
        int rx = worldPos.getX() - originX;
        int ry = worldPos.getY() - originY;
        int rz = worldPos.getZ() - originZ;
        int x, z;
        switch (rotation) {
            case 1 -> { x = rz; z = schematicDepth - 1 - rx; }
            case 2 -> { x = schematicWidth - 1 - rx; z = schematicDepth - 1 - rz; }
            case 3 -> { x = schematicWidth - 1 - rz; z = rx; }
            default -> { x = rx; z = rz; }
        }
        for (RenderRegion rr : regions) {
            Schematic.Region r = rr.source();
            int lx = x - r.offX, ly = ry - r.offY, lz = z - r.offZ;
            if (lx < 0 || lx >= r.sizeX || ly < 0 || ly >= r.sizeY || lz < 0 || lz >= r.sizeZ) continue;
            long index = ((long) ly * r.sizeZ + lz) * r.sizeX + lx;
            int paletteIndex = r.paletteIndex(index);
            BlockState state = paletteIndex < rr.palette().length ? rr.palette()[paletteIndex] : null;
            if (state == null) return null;
            return includeAir || !state.isAir() ? state : null;
        }
        return null;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static Optional<BlockState> applyProperty(BlockState state, String name, String value) {
        var property = state.getBlock().getStateManager().getProperty(name);
        if (property == null) return Optional.empty();
        Optional parsed = property.parse(value);
        return parsed.map(v -> state.with(property, (Comparable) v));
    }

    private static void refreshChunks() {
        var client = net.minecraft.client.MinecraftClient.getInstance();
        if (client.worldRenderer != null && minX <= maxX && minY <= maxY && minZ <= maxZ) {
            client.worldRenderer.scheduleBlockRenders(minX, minY, minZ, maxX, maxY, maxZ);
        }
    }
}
