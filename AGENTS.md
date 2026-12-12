# AGENTS.md

Branch `1.21.11` targets Minecraft 1.21.11 for three loaders. Shared code is in `common/`.

## Minecraft sources

Read decompiled Minecraft sources directly from the project-local jars below. Don't search `~/.gradle/caches` for them. All three use Mojang names.

- **Fabric** (Loom, official mappings)
  `fabric/.gradle/loom-cache/minecraftMaven/net/minecraft/minecraft-merged-*/1.21.11-loom.*/minecraft-merged-*-sources.jar`
  If multiple jars match, use the `minecraft-merged-<hash>` on Fabric's Gradle compile classpath.
- **Forge** (ForgeGradle, official mappings, with Forge patches)
  `forge/build/fg_cache/net/minecraftforge/forge/1.21.11-*_mapped_official_1.21.11/forge-1.21.11-*_mapped_official_1.21.11-sources.jar`
- **NeoForge** (ModDevGradle, Parchment parameter names, with NeoForge patches)
  `neoforge/build/moddev/artifacts/neoforge-21.11.*-sources.jar`

If a jar is missing, run `gradlew genSources` (Fabric) or a Gradle sync/build (Forge, NeoForge) in that loader's folder.