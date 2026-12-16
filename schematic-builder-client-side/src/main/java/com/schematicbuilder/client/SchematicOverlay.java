package com.schematicbuilder.client;

import com.schematicbuilder.litematic.Schematic;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.registry.Registries;
import net.minecraft.state.property.Property;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Client-local schematic blocks; no block changes are sent to the server. */
public final class SchematicOverlay {
    private record RenderRegion(Schematic.Region source, BlockState[] palette) {}

    private static volatile List<RenderRegion> regions = List.of();
    private static volatile Map<Long, BlockState> overlayStates = Map.of();
    private static volatile boolean enabled;
    private static volatile boolean includeAir;
    private static volatile int originX, originY, originZ, rotation;
    private static volatile int schematicWidth, schematicDepth;
    private static volatile int minX, minY, minZ, maxX, maxY, maxZ;

    // Client-thread-only: save original states so hiding the overlay restores them.
    private static final Map<Long, BlockState> originalStates = new LinkedHashMap<>();
    private static ClientWorld appliedWorld;
    private static int reconcileTicks;

    // Skip per-block listener and neighbor work; refresh the changed area in a batch.
    private static final int UPDATE_FLAGS = Block.FORCE_STATE | Block.SKIP_DROPS;

    private SchematicOverlay() {}

    public static boolean isEnabled() {
        return enabled;
    }

    public static boolean isLoaded() {
        return !overlayStates.isEmpty();
    }

    public static boolean includesAir() {
        return includeAir;
    }

    public static void load(
            Schematic schematic,
            BlockPos origin,
            int rotation,
            boolean includeAir
    ) {
        restoreApplied();

        BlockRotation blockRotation = switch (rotation & 3) {
            case 1 -> BlockRotation.CLOCKWISE_90;
            case 2 -> BlockRotation.CLOCKWISE_180;
            case 3 -> BlockRotation.COUNTERCLOCKWISE_90;
            default -> BlockRotation.NONE;
        };

        List<RenderRegion> parsed = new ArrayList<>();
        for (Schematic.Region region : schematic.regions) {
            BlockState[] palette = new BlockState[region.palette.length];

            for (int i = 0; i < palette.length; i++) {
                Schematic.PaletteEntry entry = region.palette[i];
                Identifier id = Identifier.tryParse(entry.name());

                if (id == null || !Registries.BLOCK.containsId(id)) {
                    continue;
                }

                BlockState state = Registries.BLOCK.get(id).getDefaultState();

                for (var propertyEntry : entry.properties().entrySet()) {
                    state = applyProperty(
                            state,
                            propertyEntry.getKey(),
                            propertyEntry.getValue()
                    ).orElse(state);
                }

                if (blockRotation != BlockRotation.NONE) {
                    state = state.rotate(blockRotation);
                }

                palette[i] = state;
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

        minX = origin.getX();
        minY = origin.getY();
        minZ = origin.getZ();
        maxX = minX + width - 1;
        maxY = minY + schematic.sizeY - 1;
        maxZ = minZ + depth - 1;

        regions = List.copyOf(parsed);
        overlayStates = buildOverlayStates(schematic);
        enabled = true;
        originalStates.clear();
        appliedWorld = MinecraftClient.getInstance().world;
        reconcileTicks = 0;

        applyOverlay();
        refreshChunks();
    }

    public static void toggle() {
        if (overlayStates.isEmpty()) {
            return;
        }

        if (enabled) {
            enabled = false;
            restoreApplied();
        } else {
            enabled = true;
            appliedWorld = MinecraftClient.getInstance().world;
            applyOverlay();
        }

        refreshChunks();
    }

    public static void clear() {
        enabled = false;
        restoreApplied();
        regions = List.of();
        overlayStates = Map.of();
        originalStates.clear();
        appliedWorld = null;
        refreshChunks();
    }

    /** Reapplies the client-local view after incoming chunk/block updates. */
    public static void tick(MinecraftClient client) {
        if (!enabled || overlayStates.isEmpty() || client.world == null) {
            return;
        }

        if (appliedWorld != client.world) {
            originalStates.clear();
            appliedWorld = client.world;
            applyOverlay();
        }

        if (++reconcileTicks >= 100) {
            reconcileTicks = 0;
            applyOverlay();
        }
    }

    public static BlockState stateAt(BlockPos pos) {
        if (!enabled) {
            return null;
        }
        return overlayStates.get(pos.asLong());
    }

    public static boolean isOverlayPosition(BlockPos pos) {
        return enabled && overlayStates.containsKey(pos.asLong());
    }

    /** Returns the saved server-world state hidden beneath this fake block. */
    public static BlockState originalStateAt(BlockPos pos) {
        if (!enabled) {
            return null;
        }
        return originalStates.get(pos.asLong());
    }

    /** Replaces a server-updated block with its schematic state immediately, locally. */
    public static void onServerBlockUpdate(BlockPos pos) {
        if (!isOverlayPosition(pos)) {
            return;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld world = client.world;

        if (world == null
                || world != appliedWorld
                || !world.isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4)) {
            return;
        }

        long key = pos.asLong();
        BlockState fake = overlayStates.get(key);
        BlockState current = world.getBlockState(pos);

        if (fake == null || current.equals(fake)) {
            return;
        }

        originalStates.put(key, current);
        world.setBlockState(pos, fake, UPDATE_FLAGS);

        if (client.worldRenderer != null) {
            client.worldRenderer.scheduleBlockRenders(
                    pos.getX(), pos.getY(), pos.getZ(),
                    pos.getX(), pos.getY(), pos.getZ()
            );
        }
    }

    private static Map<Long, BlockState> buildOverlayStates(Schematic schematic) {
        Map<Long, BlockState> result = new LinkedHashMap<>();

        for (RenderRegion renderRegion : regions) {
            Schematic.Region region = renderRegion.source();
            long volume = region.volume();

            for (long index = 0; index < volume; index++) {
                int paletteIndex = region.paletteIndex(index);

                if (paletteIndex >= renderRegion.palette().length) {
                    continue;
                }

                BlockState state = renderRegion.palette()[paletteIndex];

                if (state == null || (!includeAir && state.isAir())) {
                    continue;
                }

                int sourceX = (int) (index % region.sizeX);
                long yz = index / region.sizeX;
                int sourceZ = (int) (yz % region.sizeZ);
                int sourceY = (int) (yz / region.sizeZ);

                // Litematica data starts at the normalized minimum corner,
                // even when the region's declared size is negative.
                int x = region.offX + sourceX;
                int y = region.offY + sourceY;
                int z = region.offZ + sourceZ;

                int rotatedX;
                int rotatedZ;

                switch (rotation) {
                    case 1 -> {
                        rotatedX = schematicDepth - 1 - z;
                        rotatedZ = x;
                    }
                    case 2 -> {
                        rotatedX = schematicWidth - 1 - x;
                        rotatedZ = schematicDepth - 1 - z;
                    }
                    case 3 -> {
                        rotatedX = z;
                        rotatedZ = schematicWidth - 1 - x;
                    }
                    default -> {
                        rotatedX = x;
                        rotatedZ = z;
                    }
                }

                BlockPos worldPos = new BlockPos(
                        originX + rotatedX,
                        originY + y,
                        originZ + rotatedZ
                );

                result.putIfAbsent(worldPos.asLong(), state);
            }
        }

        return Map.copyOf(result);
    }

    private static void applyOverlay() {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld world = client.world;

        if (world == null || world != appliedWorld) {
            return;
        }

        boolean changed = false;

        for (Map.Entry<Long, BlockState> entry : overlayStates.entrySet()) {
            BlockPos pos = BlockPos.fromLong(entry.getKey());

            if (!world.isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4)) {
                continue;
            }

            BlockState fake = entry.getValue();
            BlockState current = world.getBlockState(pos);

            if (current.equals(fake)) {
                continue;
            }

            originalStates.put(entry.getKey(), current);
            world.setBlockState(pos, fake, UPDATE_FLAGS);
            changed = true;
        }

        if (changed) {
            refreshChunks();
        }
    }

    private static void restoreApplied() {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld world = client.world;

        if (world != null && world == appliedWorld) {
            for (Map.Entry<Long, BlockState> entry : originalStates.entrySet()) {
                BlockPos pos = BlockPos.fromLong(entry.getKey());

                if (!world.isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4)) {
                    continue;
                }

                BlockState fake = overlayStates.get(entry.getKey());

                if (fake != null && world.getBlockState(pos).equals(fake)) {
                    world.setBlockState(pos, entry.getValue(), UPDATE_FLAGS);
                }
            }
        }

        originalStates.clear();
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static Optional<BlockState> applyProperty(
            BlockState state,
            String name,
            String value
    ) {
        Property<?> property = state.getBlock().getStateManager().getProperty(name);

        if (property == null) {
            return Optional.empty();
        }

        Optional parsed = property.parse(value);

        if (parsed.isEmpty()) {
            return Optional.empty();
        }

        return Optional.of(
                withPropertyUnchecked(state, property, (Comparable) parsed.get())
        );
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static BlockState withPropertyUnchecked(
            BlockState state,
            Property property,
            Comparable value
    ) {
        return state.with(property, value);
    }

    private static void refreshChunks() {
        var client = MinecraftClient.getInstance();

        if (client.worldRenderer != null
                && minX <= maxX
                && minY <= maxY
                && minZ <= maxZ) {
            client.worldRenderer.scheduleBlockRenders(
                    minX, minY, minZ,
                    maxX, maxY, maxZ
            );
        }
    }
}
