package com.schematicbuilder.client;

import com.schematicbuilder.Config;
import com.schematicbuilder.litematic.LitematicParser;
import com.schematicbuilder.litematic.Schematic;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.stream.Stream;

/** Client-only schematic picker and fake-base controls. */
public final class SchematicScreen extends Screen {
    private static final int SLOTS = 5;
    private static final int WHITE = 0xFFFFFFFF, GRAY = 0xFFAAAAAA, GREEN = 0xFF55FF55, RED = 0xFFFF5555;
    private record Loaded(Schematic schematic, long nonAir) {}
    private static Loaded loaded;
    private static String loadedName = "";
    private static int rotation;
    private static boolean includeAir;
    private final List<Path> files = new ArrayList<>();
    private final ButtonWidget[] slots = new ButtonWidget[SLOTS];
    private int page;
    private String posX = "0", posY = "64", posZ = "0", status = "";
    private int statusColor = GRAY;
    private boolean loading;
    private TextFieldWidget xField, yField, zField;

    public SchematicScreen() {
        super(Text.literal("Client Schematic Builder"));
        scanFolder();
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null) {
            BlockPos p = mc.player.getBlockPos();
            posX = Integer.toString(p.getX()); posY = Integer.toString(p.getY()); posZ = Integer.toString(p.getZ());
        }
    }

    private void scanFolder() {
        files.clear();
        Path dir = FabricLoader.getInstance().getGameDir().resolve("schematics");
        try {
            Files.createDirectories(dir);
            try (Stream<Path> stream = Files.list(dir)) {
                stream.filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".litematic"))
                        .sorted(Comparator.comparing(p -> p.getFileName().toString().toLowerCase(Locale.ROOT)))
                        .forEach(files::add);
            }
        } catch (IOException ignored) {}
    }

    @Override protected void init() {
        int cx = width / 2, left = cx - 120, top = Math.max(8, height / 2 - 118);
        for (int i = 0; i < SLOTS; i++) {
            final int slot = i;
            slots[i] = addDrawableChild(ButtonWidget.builder(Text.empty(), b -> {
                int index = page * SLOTS + slot;
                if (index < files.size()) loadFile(files.get(index));
            }).dimensions(left, top + 53 + i * 19, 240, 17).build());
        }
        addDrawableChild(ButtonWidget.builder(Text.literal("<"), b -> { if (page > 0) { page--; refreshSlots(); } })
                .dimensions(left, top + 151, 24, 17).build());
        addDrawableChild(ButtonWidget.builder(Text.literal(">"), b -> { if ((page + 1) * SLOTS < files.size()) { page++; refreshSlots(); } })
                .dimensions(left + 216, top + 151, 24, 17).build());
        xField = field(left + 28, top + 174, posX, s -> posX = s);
        yField = field(left + 96, top + 174, posY, s -> posY = s);
        zField = field(left + 164, top + 174, posZ, s -> posZ = s);
        addDrawableChild(xField); addDrawableChild(yField); addDrawableChild(zField);
        addDrawableChild(ButtonWidget.builder(Text.literal("Rotation: " + rotation * 90 + "°"), b -> {
            rotation = (rotation + 1) % 4; b.setMessage(Text.literal("Rotation: " + rotation * 90 + "°"));
        }).dimensions(left, top + 197, 116, 19).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Include air: " + (includeAir ? "ON" : "OFF")), b -> {
            includeAir = !includeAir; b.setMessage(Text.literal("Include air: " + (includeAir ? "ON" : "OFF")));
        }).dimensions(left + 124, top + 197, 116, 19).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Place / replace fake base"), b -> place())
                .dimensions(left, top + 221, 150, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal(SchematicOverlay.isEnabled() ? "Hide fake base" : "Show fake base"), b -> {
            if (!SchematicOverlay.isLoaded()) setStatus("Select a schematic first.", RED);
            else { SchematicOverlay.toggle(); b.setMessage(Text.literal(SchematicOverlay.isEnabled() ? "Hide fake base" : "Show fake base")); }
        }).dimensions(left + 156, top + 221, 84, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Clear"), b -> { SchematicOverlay.clear(); setStatus("Fake base cleared.", GREEN); })
                .dimensions(left, top + 245, 72, 18).build());
        refreshSlots();
    }

    private TextFieldWidget field(int x, int y, String value, java.util.function.Consumer<String> changed) {
        TextFieldWidget field = new TextFieldWidget(textRenderer, x, y, 58, 17, Text.empty());
        field.setTextPredicate(s -> s.matches("-?\\d{0,9}")); field.setText(value); field.setChangedListener(changed);
        return field;
    }

    private void refreshSlots() {
        int pages = Math.max(1, (files.size() + SLOTS - 1) / SLOTS);
        page = Math.max(0, Math.min(page, pages - 1));
        for (int i = 0; i < SLOTS; i++) {
            int index = page * SLOTS + i;
            slots[i].visible = index < files.size();
            if (slots[i].visible) slots[i].setMessage(Text.literal(textRenderer.trimToWidth(files.get(index).getFileName().toString(), 228)));
        }
    }

    public void filesDragged(List<Path> paths) { handleDrop(paths); }
    public void onFilesDropped(List<Path> paths) { handleDrop(paths); }
    private void handleDrop(List<Path> paths) {
        paths.stream().filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".litematic"))
                .findFirst().ifPresentOrElse(this::loadFile, () -> setStatus("Choose a .litematic file.", RED));
    }

    private void loadFile(Path path) {
        if (loading) return;
        loading = true;
        String name = path.getFileName().toString(); setStatus("Reading " + name + "...", GRAY);
        CompletableFuture.supplyAsync(() -> {
            try {
                if (Files.size(path) > Config.maxFileBytes()) throw new IOException("File exceeds " + Config.maxFileMb + " MB");
                Schematic schematic = LitematicParser.parse(Files.readAllBytes(path), Config.maxDecompressedBytes(), Config.maxBlocks);
                return new Loaded(schematic, schematic.countNonAir());
            } catch (IOException e) { throw new CompletionException(e); }
        }).whenComplete((result, error) -> MinecraftClient.getInstance().execute(() -> {
            loading = false;
            if (error != null) {
                Throwable cause = error.getCause() == null ? error : error.getCause();
                setStatus("Could not read file: " + cause.getMessage(), RED);
            } else { loaded = result; loadedName = name; setStatus("Loaded " + name, GREEN); }
        }));
    }

    private void place() {
        if (loaded == null) { setStatus("Select a .litematic file first.", RED); return; }
        try {
            BlockPos origin = new BlockPos(Integer.parseInt(posX), Integer.parseInt(posY), Integer.parseInt(posZ));
            SchematicOverlay.load(loaded.schematic(), origin, rotation, includeAir);
            setStatus("Fake base shown locally. Other players will not see it.", GREEN);
        } catch (NumberFormatException e) { setStatus("Enter valid X, Y and Z coordinates.", RED); }
    }

    private void setStatus(String message, int color) { status = message; statusColor = color; }

    @Override public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        int cx = width / 2, left = cx - 120, top = Math.max(8, height / 2 - 118);
        context.drawCenteredTextWithShadow(textRenderer, title, cx, top, WHITE);
        context.drawCenteredTextWithShadow(textRenderer, Text.literal("Choose a file from .minecraft/schematics/"), cx, top + 15, GRAY);
        context.drawCenteredTextWithShadow(textRenderer,
                Text.literal(loaded == null ? "No schematic loaded" : loadedName + "  |  " + loaded.schematic().sizeX + "×" + loaded.schematic().sizeY + "×" + loaded.schematic().sizeZ + "  |  " + loaded.nonAir() + " blocks"),
                cx, top + 34, loaded == null ? GRAY : GREEN);
        context.drawCenteredTextWithShadow(textRenderer, Text.literal("schematics/  " + (page + 1) + "/" + Math.max(1, (files.size() + SLOTS - 1) / SLOTS)), cx, top + 155, GRAY);
        context.drawTextWithShadow(textRenderer, Text.literal("X"), left + 10, top + 178, WHITE);
        context.drawTextWithShadow(textRenderer, Text.literal("Y"), left + 78, top + 178, WHITE);
        context.drawTextWithShadow(textRenderer, Text.literal("Z"), left + 146, top + 178, WHITE);
        if (SchematicOverlay.isEnabled()) context.drawCenteredTextWithShadow(textRenderer, Text.literal("Fake base: ON (client only)"), cx, top + 269, GREEN);
        if (!status.isEmpty()) context.drawCenteredTextWithShadow(textRenderer, Text.literal(textRenderer.trimToWidth(status, width - 16)), cx, top + 282, statusColor);
    }
}
