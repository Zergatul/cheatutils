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

## Gradle

Use Java 21. Do not pass `--console=plain` to Gradle. It makes Loom regenerate `launch.cfg` without ANSI colors, which also disables colors in IDE run logs.

## Testing Minecraft behavior

Choose the smallest test that exercises the behavior.

- `test` runs ordinary JUnit tests for logic independent of Fabric Loader.
- `clientTest` runs JUnit with Fabric Loader and mixins. Use `ClientSession` for controlled ticks, joins, disconnects and dimension changes.
- `runClientGameTest` launches Minecraft in an isolated directory with real rendering, input and an integrated server using our own test framework.

`test` and `clientTest` are Fabric-only. Game tests work on all three loaders. Run them on the loader you are working on, Fabric by default. Also run relevant tests on Forge and NeoForge when changing their code or any mixin or event that depends on code they patch.

When a change would otherwise need an in-game check, try a game test before asking the user to verify it.

Before writing, modifying, running or debugging game tests, read [Game Testing](docs/GameTesting.md).

Never run two `runClientGameTest` invocations concurrently in the same checkout, even for different tests or loaders.
