# AGENTS.md

Branch `1.20.1` targets Minecraft 1.20.1 for two loaders: Fabric and Forge. There is no NeoForge project. Shared code is in `common/`. `fabric/` and `forge/` are separate Gradle projects, there is no root build.

This branch is behind the newer ones (`1.21.1`, `1.21.11`, `26.x`). Many classes there have different packages or structure, so check that a class exists here before relying on knowledge from another branch.

## Minecraft sources

Read decompiled Minecraft sources directly from the project-local jars below. Don't search `~/.gradle/caches` for them. Both use Mojang names.

- **Fabric** (Loom, official mappings)
  `fabric/.gradle/loom-cache/minecraftMaven/net/minecraft/minecraft-merged-*/1.20.1-loom.*/minecraft-merged-*-sources.jar`
  If multiple jars match, use the `minecraft-merged-<hash>` on Fabric's Gradle compile classpath.
- **Forge** (ForgeGradle, official mappings, with Forge patches)
  `forge/build/fg_cache/net/minecraftforge/forge/1.20.1-*_mapped_official_1.20.1/forge-1.20.1-*_mapped_official_1.20.1-sources.jar`

If a jar is missing, run `gradlew genSources` in `fabric/`, or sync the `forge/` project in the IDE. A command line Forge build doesn't create the sources jar, and `gradlew clean` in `forge/` deletes it.

## Web app

Shared web files come from the `cheatutils-web` submodule, `common/resources/web` contains only `modules.js` and module components. Builds merge both into `web/` and fail on duplicates, so keep each relative path in only one of them. Changes in the submodule affect all Minecraft versions.

## Java 17

Code must compile with Java 17. Newer branches use Java 21 or 25, so when porting replace pattern matching in `switch`, `List.getFirst()`/`getLast()`/`reversed()`, `Math.clamp()` and other newer language features and APIs.

Submodules have their own branches for this version:

- `java-scripting-language`: branch `java-17`
- `mixin-plugin`: branch `mixin-0.8.5`

## Obfuscation

Both loaders run obfuscated in production: Fabric uses intermediary names, Forge uses Mojang class names with SRG member names. Development runs use Mojang names, so they don't reveal mistakes here.

- Mixins need refmap entries. Don't set `remap = false` for Minecraft targets.
- Reflection and class names stored in configs or scripts must go through `ClassRemapper`.
- Access to private members goes to both `fabric/src/main/resources/cheatutils.classtweaker` and `forge/src/main/resources/META-INF/accesstransformer.cfg` (SRG names), or to an accessor mixin.

## Mixins

Forge for 1.20.1 ships Mixin 0.8.5 without MixinExtras. Don't use MixinExtras and don't add it as a dependency. Use the injectors from `mixin-plugin` (package `com.zergatul.mixin`) instead. They must not use Mixin API newer than 0.8.5, and must also work on the newer Mixin that comes with recent Fabric Loader versions.

When porting an injector, note that Mixin 0.8.5 has no injector order, and its `checkTargetForNode` rejects static handlers in non-static methods.

Common mixins have to be registered in both `fabric/src/main/resources/cheatutils.mixins.json` and `forge/src/main/resources/cheatutils.mixins.json`.

## Gradle

Use Java 17, also for running Gradle itself. The wrapper version doesn't support Java 25, so set `JAVA_HOME` if default Java is newer.

Do not pass `--console=plain` to Gradle. It makes Loom regenerate `launch.cfg` without ANSI colors, which also disables colors in IDE run logs.

Do not run Fabric and Forge builds at the same time in the same checkout. Both build `mixin-plugin/annotation-processor` in place.

Verify changes on the loader you are working on, Fabric by default. Build both when changing mixins, access wideners/transformers or loader specific code.

## Testing

There are no JUnit or game tests in this branch, so `gradlew test` doesn't check anything. Run the relevant smoke tests from `fabric/`:

- `scriptingSmokeTest` compiles and executes scripts.
- `httpApiSmokeTest` covers HTTP API routing and responses.
- `schematicaFormatSmokeTest` covers schematic formats and transformations.

`EventExecutorSmokeTest` and `ConfigMigrationSmokeTest` in `common/test` have no Gradle tasks.

These tests don't launch Minecraft. Ask the user to verify rendering, mixins and in-game behavior.
