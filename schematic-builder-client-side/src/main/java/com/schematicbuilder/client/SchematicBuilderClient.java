package com.schematicbuilder.client;

import com.schematicbuilder.Config;
import com.schematicbuilder.SchematicBuilder;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

public class SchematicBuilderClient implements ClientModInitializer {
    public static KeyBinding openKey;
    public static KeyBinding toggleKey;

    @Override
    public void onInitializeClient() {
        Config.load();

        KeyBinding.Category category =
                KeyBinding.Category.create(Identifier.of(SchematicBuilder.MOD_ID, "main"));

        openKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.schematicbuilder.open",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_C,
                category
        ));

        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.schematicbuilder.toggle",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_G,
                category
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            SchematicOverlay.tick(client);

            while (openKey.wasPressed()) {
                if (client.currentScreen == null && client.player != null) {
                    client.setScreen(new SchematicScreen());
                }
            }

            while (toggleKey.wasPressed()) {
                if (client.currentScreen == null && client.player != null) {
                    SchematicOverlay.toggle();
                }
            }
        });
    }
}
