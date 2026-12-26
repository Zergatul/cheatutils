## Forge: obfuscated runtime names of methods and fields

This is a Forge build for Minecraft 1.20.4 or older. These Forge versions run Minecraft with Mojang class names, but with obfuscated (SRG) names of methods and fields:

- Minecraft classes have normal names, like `net.minecraft.client.Minecraft`. `search_classes` returns them.
- Minecraft methods are named like `m_91087_`, and fields like `f_91074_`.
- Mojang names of methods and fields from decompiled sources or documentation, such as `Minecraft.getInstance()`, do not resolve through Java interop.
- Methods and fields added by Forge, and members of Forge and library classes, have normal names.

Prefer CheatUtils APIs over Java interop with Minecraft methods or fields.

If a task really needs Minecraft Java interop, you can translate Mojang names to runtime names with the official mapping files. Find the download URLs yourself from the official sources, and use the files for the exact Minecraft version shown in the API header (`cheatutils://docs/api`):

1. Mojang's official client mappings (ProGuard format). The version manifest links to them. They map Mojang names to Mojang's obfuscated names.
2. MCPConfig `joined.tsrg` (TSRG format), published by MinecraftForge. It maps Mojang's obfuscated names to SRG names such as `m_91087_` and `f_91074_`.

Chain the two files: Mojang name → obfuscated name → SRG name. Translate every method and field you use the same way, and check your names with `compile_script` before saving.

If you cannot download the mapping files, do not guess SRG names. Tell the user that the task needs Minecraft Java interop, which works best on Minecraft 26.1 or newer.

Java interop with JDK classes, such as `java.lang.Math`, still works normally.
