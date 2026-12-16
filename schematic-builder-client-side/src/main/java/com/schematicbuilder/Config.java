package com.schematicbuilder;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** Client-side parser safety limits. */
public final class Config {
    public static int maxFileMb = 32;
    public static int maxDecompressedMb = 256;
    public static long maxBlocks = 50_000_000L;

    private Config() {}

    public static long maxFileBytes() { return maxFileMb * 1024L * 1024L; }
    public static long maxDecompressedBytes() { return maxDecompressedMb * 1024L * 1024L; }

    public static void load() {
        Path file = FabricLoader.getInstance().getConfigDir().resolve("schematicbuilder.properties");
        Properties p = new Properties();
        if (Files.exists(file)) {
            try (InputStream in = Files.newInputStream(file)) { p.load(in); }
            catch (IOException e) { SchematicBuilder.LOGGER.warn("Could not read {}: {}", file, e.getMessage()); }
        }
        maxFileMb = clamp(readLong(p, "maxFileMb", maxFileMb), 1, 256);
        maxDecompressedMb = clamp(readLong(p, "maxDecompressedMb", maxDecompressedMb), 8, 2048);
        maxBlocks = Math.max(1000L, readLong(p, "maxBlocks", maxBlocks));
        p.setProperty("maxFileMb", Integer.toString(maxFileMb));
        p.setProperty("maxDecompressedMb", Integer.toString(maxDecompressedMb));
        p.setProperty("maxBlocks", Long.toString(maxBlocks));
        try (OutputStream out = Files.newOutputStream(file)) { p.store(out, "Schematic Builder client config"); }
        catch (IOException e) { SchematicBuilder.LOGGER.warn("Could not write {}: {}", file, e.getMessage()); }
    }

    private static long readLong(Properties p, String key, long fallback) {
        try { return Long.parseLong(p.getProperty(key, Long.toString(fallback)).trim()); }
        catch (NumberFormatException e) { return fallback; }
    }

    private static int clamp(long value, int min, int max) { return (int) Math.max(min, Math.min(max, value)); }
}
