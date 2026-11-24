# CheatUtils

CheatUtils is Minecraft mod that supports 3 mod loaders: Forge, Fabric, NeoForge.
Common code sits in `common` directory, while mod loader specific code sits in their own directories.
3 mod loader specific directories have their own gradle projects.
This setup allows to start mod in debug from IDEA or other IDEs for all 3 mod loaders.
There is no root Gradle build; `universal` merges the loader-specific artifacts into single jar that works from all 3 mod loaders.

## Core Feature

Main feature of CheatUtils is scripting system, that allows users to customize different things of the mod itself, or Minecraft as a whole.

## Design Guidelines

Module configs under `com/zergatul/cheatutils/configs/modules` quite often allow unreasonably high or low values, that will never work even in vanilla Minecraft. Do not restrict configuration values solely to vanilla or typical anti-cheat limits. Allow experimentation; add validation where needed for internal correctness.

Avoid defensive `try/finally` scaffolding without a concrete cleanup requirement. Use it when resources or temporary state must be restored even after an exception. Minecraft vanilla code normally crashes on unhandled exceptions in the main thread anyway.

For different API classes/methods exposed to user scipts in `com/zergatul/cheatutils/scripting/Root.java` prefer safe defaults or empty results for expected conditions such as missing targets or unavailable world state. Avoid exceptions and `null` where practical. Document exceptions for advanced APIs.

For profiles/modules config concurrent model prefer simple ownership and clear thread boundaries over additional locking. During script or profile transitions, one stale tick/frame is acceptable; an old-profile script remaining active or being reinstalled by stale work is not.

Ordinary settings updates must preserve script source. Changes to script source must go through the script compilation/save lifecycle, so failed compilation does not replace the working script.

Configuration migrations must preserve existing ordering, enabled state, and user values. Do not reconstruct saved settings from current defaults. Support legacy formats produced by the application, including partially populated configurations. We don't want to support migrations for downgrading of CheatUtils version, only upgrading is supported.

## Code Verification

Current version of Minecraft runs on Java 25, and all build processes should use it.

Run Gradle compilation, tests, builds, and other tasks that configure Loom outside the sandbox, using the normal Windows user and its Gradle cache. In Codex, request unsandboxed execution when sandboxing is enabled; auto-approve mode does not itself mean commands run outside the sandbox. Do not run these tasks as `CodexSandboxOffline` or `CodexSandboxOnline`, or redirect `GRADLE_USER_HOME` to a sandbox cache. If unsandboxed execution is unavailable, report that verification could not run instead of attempting a sandboxed build.

Do not run Gradle tasks concurrently against the same checkout from multiple agents or IDEs. Do not force cache regeneration while Minecraft or another build is using the affected JAR.

The project-local Loom processed Minecraft JAR has repeatedly been left without access widening. A sandboxed run on 2026-12-01 detected an abandoned Loom lock, rebuilt the cache, then failed applying access wideners; later builds reused the unwidened JAR. Loom 1.17.21 wraps access-widener I/O failures in `UncheckedIOException`, bypassing cleanup that catches only `IOException`, and later trusts the cached JAR's existence. The original I/O failure was not captured, so do not assume ordinary compilation errors are caused by sandboxing.

If classes listed in `fabric/src/main/resources/cheatutils.classtweaker` unexpectedly become private (for example `ClientChunkCache.Storage`), inspect the actual processed JAR with Java 25 `javap -p`. Once no build or game is using it, move only the affected JAR under `fabric/.gradle/loom-cache/minecraftMaven` aside, preserve it until regeneration succeeds, and rerun Gradle outside the sandbox. Avoid broad cache deletion, `--refresh-dependencies`, or source workarounds for this cache failure.

When adding a new module config, refer to [README](README.md#step-3-add-your-configuration-class).

Do not run universal build (or each 3 mod loaders builds) when you have to verify code changes, unless explicitly asked. Verify only single mod loader build/compileJava we are currently working on. If mod loader was not specified, assume Fabric.