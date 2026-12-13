## Fabric: obfuscated runtime names

This is a Fabric build for Minecraft 1.21.11 or older. These Fabric versions run Minecraft with obfuscated (intermediary) names, not Mojang names:

- Minecraft classes are named like `net.minecraft.class_310`, methods like `method_1551`, and fields like `field_1724`.
- Mojang names from decompiled sources or documentation, such as `net.minecraft.client.Minecraft`, do not resolve through Java interop.
- `search_classes` returns runtime names, so Minecraft classes appear under their obfuscated names.

Prefer CheatUtils APIs over Java interop with Minecraft classes, fields, or methods.

If a task really needs Minecraft Java interop, you can translate Mojang names to runtime names with the official mapping files. Find the download URLs yourself from the official sources, and use the files for the exact Minecraft version shown in the API header (`cheatutils://docs/api`):

1. Mojang's official client mappings (ProGuard format). The version manifest links to them. They map Mojang names to Mojang's obfuscated names.
2. Fabric's intermediary mappings (Tiny format), published by FabricMC. They map Mojang's obfuscated names to intermediary names such as `class_310`, `method_1551`, and `field_1724`.

Chain the two files: Mojang name → obfuscated name → intermediary name. Translate every class, method, and field you use the same way. Verify class names with `search_classes`, and check your names with `compile_script` before saving.

If you cannot download the mapping files, do not guess intermediary names. Tell the user that the task needs Minecraft Java interop, which works best on a Forge or NeoForge build, or on a Fabric build for Minecraft 26.1 or newer.

Java interop with JDK classes, such as `java.lang.Math`, still works normally.
