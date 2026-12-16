package com.schematicbuilder.litematic;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** A parsed .litematic file. */
public final class Schematic {
    public final String name;
    public final List<Region> regions = new ArrayList<>();
    public int sizeX, sizeY, sizeZ;

    public Schematic(String name) {
        this.name = name;
    }

    public record PaletteEntry(String name, Map<String, String> properties) {
        public boolean isAir() {
            return name.equals("minecraft:air")
                    || name.equals("minecraft:cave_air")
                    || name.equals("minecraft:void_air");
        }
    }

    public static final class Region {
        public final String name;
        public final int minX, minY, minZ;
        public final int sizeX, sizeY, sizeZ;

        /** True when the region's source array runs toward negative world coordinates on that axis. */
        public final boolean negativeX, negativeY, negativeZ;

        /** Offset of this region's minimum corner from the schematic's overall minimum corner. */
        public int offX, offY, offZ;

        public final PaletteEntry[] palette;
        private final long[] data;
        private final int bits;
        private final long mask;

        Region(
                String name,
                int minX, int minY, int minZ,
                int sizeX, int sizeY, int sizeZ,
                boolean negativeX, boolean negativeY, boolean negativeZ,
                PaletteEntry[] palette,
                long[] data,
                int bits
        ) {
            this.name = name;
            this.minX = minX;
            this.minY = minY;
            this.minZ = minZ;
            this.sizeX = sizeX;
            this.sizeY = sizeY;
            this.sizeZ = sizeZ;
            this.negativeX = negativeX;
            this.negativeY = negativeY;
            this.negativeZ = negativeZ;
            this.palette = palette;
            this.data = data;
            this.bits = bits;
            this.mask = (1L << bits) - 1L;
        }

        public long volume() {
            return (long) sizeX * sizeY * sizeZ;
        }

        /** Palette index at linear index (y * sizeZ + z) * sizeX + x. */
        public int paletteIndex(long index) {
            long bitPos = index * bits;
            int start = (int) (bitPos >>> 6);
            int end = (int) (((index + 1) * bits - 1) >>> 6);
            int offset = (int) (bitPos & 63L);

            if (start == end) {
                return (int) ((data[start] >>> offset) & mask);
            }

            int endOffset = 64 - offset;
            return (int) (((data[start] >>> offset) | (data[end] << endOffset)) & mask);
        }
    }

    void finish() {
        int gx = Integer.MAX_VALUE;
        int gy = Integer.MAX_VALUE;
        int gz = Integer.MAX_VALUE;

        for (Region region : regions) {
            gx = Math.min(gx, region.minX);
            gy = Math.min(gy, region.minY);
            gz = Math.min(gz, region.minZ);
        }

        sizeX = sizeY = sizeZ = 0;

        for (Region region : regions) {
            region.offX = region.minX - gx;
            region.offY = region.minY - gy;
            region.offZ = region.minZ - gz;

            sizeX = Math.max(sizeX, region.offX + region.sizeX);
            sizeY = Math.max(sizeY, region.offY + region.sizeY);
            sizeZ = Math.max(sizeZ, region.offZ + region.sizeZ);
        }
    }

    public long volume() {
        long volume = 0;
        for (Region region : regions) {
            volume += region.volume();
        }
        return volume;
    }

    public long countNonAir() {
        long count = 0;

        for (Region region : regions) {
            boolean[] air = new boolean[region.palette.length];

            for (int i = 0; i < air.length; i++) {
                air[i] = region.palette[i].isAir();
            }

            for (long i = 0; i < region.volume(); i++) {
                int paletteIndex = region.paletteIndex(i);
                if (paletteIndex < air.length && !air[paletteIndex]) {
                    count++;
                }
            }
        }

        return count;
    }
}
