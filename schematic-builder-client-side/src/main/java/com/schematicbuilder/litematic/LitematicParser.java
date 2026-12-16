package com.schematicbuilder.litematic;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Reads Litematica's gzip-compressed .litematic NBT format. */
public final class LitematicParser {
    private LitematicParser() {}

    public static Schematic parse(byte[] bytes, long maxDecompressedBytes, long maxBlocks)
            throws IOException {
        Map<String, Object> root =
                NbtReader.readGzipped(new ByteArrayInputStream(bytes), maxDecompressedBytes);

        Map<String, Object> metadata = compound(root, "Metadata");
        Map<String, Object> regions = compound(root, "Regions");

        if (regions.isEmpty()) {
            throw new IOException("This file has no regions - is it really a .litematic?");
        }

        Schematic schematic = new Schematic(string(metadata, "Name", "schematic"));
        long totalBlocks = 0;

        for (Map.Entry<String, Object> entry : regions.entrySet()) {
            if (!(entry.getValue() instanceof Map)) {
                continue;
            }

            Map<String, Object> region = castMap(entry.getValue());
            Map<String, Object> position = compound(region, "Position");
            Map<String, Object> size = compound(region, "Size");

            int px = intValue(position, "x");
            int py = intValue(position, "y");
            int pz = intValue(position, "z");
            int sx = intValue(size, "x");
            int sy = intValue(size, "y");
            int sz = intValue(size, "z");

            if (sx == 0 || sy == 0 || sz == 0) {
                continue;
            }

            int absX = Math.abs(sx);
            int absY = Math.abs(sy);
            int absZ = Math.abs(sz);

            // Position is the starting corner; negative sizes extend toward negative coordinates.
            int minX = sx < 0 ? px + sx + 1 : px;
            int minY = sy < 0 ? py + sy + 1 : py;
            int minZ = sz < 0 ? pz + sz + 1 : pz;

            long volume = (long) absX * absY * absZ;
            totalBlocks += volume;

            if (totalBlocks > maxBlocks) {
                throw new IOException("Schematic is too big (limit is " + maxBlocks + " blocks)");
            }

            List<Object> rawPalette = list(region, "BlockStatePalette");
            if (rawPalette.isEmpty()) {
                throw new IOException("Region '" + entry.getKey() + "' has an empty block palette");
            }

            Schematic.PaletteEntry[] palette = new Schematic.PaletteEntry[rawPalette.size()];

            for (int i = 0; i < palette.length; i++) {
                if (!(rawPalette.get(i) instanceof Map)) {
                    throw new IOException("Corrupt block palette");
                }

                Map<String, Object> paletteEntry = castMap(rawPalette.get(i));
                Map<String, String> properties = new LinkedHashMap<>();

                for (Map.Entry<String, Object> property :
                        compound(paletteEntry, "Properties").entrySet()) {
                    properties.put(property.getKey(), String.valueOf(property.getValue()));
                }

                palette[i] = new Schematic.PaletteEntry(
                        string(paletteEntry, "Name", "minecraft:air"),
                        properties
                );
            }

            Object statesObject = region.get("BlockStates");
            if (!(statesObject instanceof long[] data)) {
                throw new IOException("Region '" + entry.getKey() + "' has no block data");
            }

            int bits = Math.max(2, 32 - Integer.numberOfLeadingZeros(palette.length - 1));
            long neededLongs = (volume * bits + 63L) / 64L;

            if (data.length < neededLongs) {
                throw new IOException("Region '" + entry.getKey() + "' has truncated block data");
            }

            schematic.regions.add(new Schematic.Region(
                    entry.getKey(),
                    minX, minY, minZ,
                    absX, absY, absZ,
                    sx < 0, sy < 0, sz < 0,
                    palette,
                    data,
                    bits
            ));
        }

        if (schematic.regions.isEmpty()) {
            throw new IOException("This file contains no blocks");
        }

        schematic.finish();
        return schematic;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> castMap(Object value) {
        return (Map<String, Object>) value;
    }

    private static Map<String, Object> compound(Map<String, Object> map, String key) {
        Object value = map.get(key);
        return value instanceof Map ? castMap(value) : Collections.emptyMap();
    }

    @SuppressWarnings("unchecked")
    private static List<Object> list(Map<String, Object> map, String key) {
        Object value = map.get(key);
        return value instanceof List ? (List<Object>) value : Collections.emptyList();
    }

    private static String string(Map<String, Object> map, String key, String fallback) {
        Object value = map.get(key);
        return value instanceof String string ? string : fallback;
    }

    private static int intValue(Map<String, Object> map, String key) {
        Object value = map.get(key);
        return value instanceof Number number ? number.intValue() : 0;
    }
}
