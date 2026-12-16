# AGENTS.md

Branch `1.21.1` targets Minecraft 1.21.1 for three loaders. Shared code is in `common/`.

## Minecraft sources

Read decompiled Minecraft sources directly from the project-local jars below. Don't search `~/.gradle/caches` for them. All three use Mojang names.

- **Fabric** (Loom, official mappings)
  `fabric/.gradle/loom-cache/minecraftMaven/net/minecraft/minecraft-merged-*/1.21.1-loom.*/minecraft-merged-*-sources.jar`
  If multiple jars match, use the `minecraft-merged-<hash>` on Fabric's Gradle compile classpath.
- **Forge** (ForgeGradle, official mappings, with Forge patches)
  `forge/.gradle/mavenizer/repo/net/minecraftforge/forge/1.21.1-*/forge-1.21.1-*-sources.jar`
- **NeoForge** (ModDevGradle, Parchment parameter names, with NeoForge patches)
  `neoforge/build/moddev/artifacts/neoforge-21.1.*-sources.jar`

If a jar is missing, run `gradlew genSources` (Fabric) or a Gradle sync/build (Forge, NeoForge) in that loader's folder.

## Mixins

Forge for 1.21.1 doesn't ship MixinExtras, so mixins in `common/` must not use it. Use the injectors from `mixin-plugin` (package `com.zergatul.mixin`) instead. Mixins that only load on Fabric or NeoForge can use MixinExtras.

Newer branches use MixinExtras in common mixins. When porting one:

- `@ModifyExpressionValue` on an invocation becomes a static `@ModifyInvocationResult`. Capture operands of the invocation with `@InvokeArgument` or `@InvokeReceiver`, and arguments of the method being injected into with `@MethodArgument` instead of `@Local(argsOnly = true)`.
- `@WrapWithCondition` becomes a static `@WrapInvocationInsideIfCondition`.

## Testing Minecraft behavior on Fabric

Run Gradle tasks from `fabric` with Java 21. Don't pass `--console=plain`: Loom then regenerates `launch.cfg` without ANSI colors, and IDE run configurations log without colors.
