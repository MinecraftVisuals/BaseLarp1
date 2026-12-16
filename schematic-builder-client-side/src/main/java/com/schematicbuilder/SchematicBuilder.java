package com.schematicbuilder;

import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Common entry point intentionally contains no server hooks or networking. */
public final class SchematicBuilder implements ModInitializer {
    public static final String MOD_ID = "schematicbuilder";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        LOGGER.info("Schematic Builder client overlay loaded");
    }
}
