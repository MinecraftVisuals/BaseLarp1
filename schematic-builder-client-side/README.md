# Schematic Builder (Fabric 1.21.11)

A client-only fake-base viewer for `.litematic` files. It does not send schematic data to a server and never places real blocks.

## Use

1. Install the mod in your client `mods/` folder with Fabric Loader and Fabric API. No server installation is needed.
2. Put `.litematic` files in `.minecraft/schematics/`.
3. Press **C** (rebindable in Controls → Schematic Builder), choose a file, set the origin and rotation, then select **Place / replace fake base**.
4. Press **G** to toggle the fake base on or off. The menu also has show/hide and clear buttons.

The fake base is drawn by the client chunk renderer. Blocks underneath are replaced in the rendered view, including schematic air when **Include air** is on. World state, collisions, interaction, redstone, fluids and other players are not changed. You can walk through the fake base. It is local to the client and disappears when cleared or when the game exits.

The file picker lists `.litematic` files in `.minecraft/schematics/`; it does not require dragging files into the game window.

## Current scope

Block states and their properties are rendered as ordinary Minecraft block models, not as translucent holograms. This renderer currently handles block states only. Litematica block-entity NBT (chest inventories, sign text, banner patterns, head skins), item frames, armor stands and other schematic entities are not yet displayed. Because this is a render-only view, it does not simulate neighbour updates, redstone or water behavior.

Only blocks known to the current client can be rendered. Large schematics can take time to read and rebuild their affected chunks.

## Building

Needs JDK 21 and Gradle 9.2+ (no wrapper is included).

```sh
gradle build
```

The jar is in `build/libs/`.

## License

MIT
