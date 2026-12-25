# CheatUtils

CheatUtils is Minecraft mod that supports 3 mod loaders: Forge, Fabric, NeoForge.
Common code sits in `common` directory, while mod loader specific code sits in their own directories.
3 mod loader specific directories have their own gradle projects.
This setup allows to start mod in debug from IDEA or other IDEs for all 3 mod loaders.
There is no root Gradle build; `universal` merges the loader-specific artifacts into single jar that works from all 3 mod loaders.

## Core Feature

Main feature of CheatUtils is scripting system, that allows users to customize different things of the mod itself, or Minecraft as a whole.

## Minecraft sources

Read decompiled Minecraft sources directly from these project-local JARs. Use Fabric for vanilla code and the corresponding patched JAR for loader-specific behavior. Paths are relative to the repository root.

- **Fabric** (Loom) `fabric/.gradle/loom-cache/minecraftMaven/net/minecraft/minecraft-merged-*/26.4/*-sources.jar`
- **Forge** (ForgeGradle) `forge/.gradle/mavenizer/repo/net/minecraftforge/forge/26.4-*/*-sources.jar`
- **NeoForge** (ModDevGradle) `neoforge/build/moddev/artifacts/minecraft-patched-26.4.*-sources.jar`

Old versions can coexist. Match the loader's `gradle.properties` (`minecraft_version`, plus `forge_version` or `neo_version` where applicable). If multiple Fabric hashes match, use the one on the compile classpath. If sources are missing, run `.\gradlew.bat genSources` for Fabric or sync the Forge or NeoForge Gradle project, following the Gradle rules below.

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

### Testing Minecraft behavior

Choose the smallest test that exercises the behavior. `test` and `clientTest` exist only on Fabric. `runClientGameTest` works from `fabric`, `forge` and `neoforge`, with the same tests. Use Java 25. Don't pass `--console=plain`: Loom then regenerates `launch.cfg` without ANSI colors, and IDE run configurations log without colors.

- `test` runs ordinary JUnit tests for logic that can run without Fabric Loader.
- `clientTest` runs JUnit with Fabric Loader and mixins. Use the stripped client and `ClientSession` for controlled ticks, joins, disconnects and dimension changes.
- `runClientGameTest` launches Minecraft in an isolated directory with real rendering, input and an integrated server. This is our own framework (`common/gametest/java/com/zergatul/cheatutils/gametest/framework`), not Fabric's or Mojang's GameTest. Use it for behavior that depends on these systems. When a change would otherwise need an in-game check, try a game test before asking the user to verify it.

Run game tests on the mod loader you are working on, Fabric by default. Also run relevant tests on Forge and NeoForge when the change touches their code, or mixins and events that depend on code patched by them.

**Default game test worlds**

`context.worldBuilder().create()` starts a singleplayer Superflat world with seed `1`, Survival mode and Normal difficulty. Hardcore, commands, structures and the bonus chest are off. The day and weather cycles are frozen and natural mob spawning is disabled. The respawn radius is `0` blocks. Place test fixtures relative to the player's actual position. Override defaults before creation, for example `context.worldBuilder().preset(WorldPresets.NORMAL).seed(5).allowCommands().create()`.

Worlds are stored in memory and never reach the disk. A closed world can be opened again with `world.getWorldSave().open()` until the end of the test. Code that converts a world path with `Path.toFile()` fails in game tests, use `java.nio.file.Files`.

**Time in game tests**

The test runs on the client thread and time stands still until it asks for ticks. `waitTick()` runs one client tick with one rendered frame, delivers packets to the server, runs one server tick, and delivers packets back. The client handles them in the next tick. Nothing else advances the game, so tick counts are exact and there are no races between client and server.

Ticks run as fast as possible, usually much faster than 20 per second. `Util.getMillis()` and `Util.getNanos()` advance by exactly 50 ms per tick, so toasts and vanilla animations are reproducible. `System.nanoTime()` still returns the real time: code which uses it sees very short ticks. Use `Util.getNanos()` for gameplay delays and animations, and `System.nanoTime()` for background threads, timeouts and performance measurements, because the test clock stands still between ticks. `waitFor(condition)` fails only after both 200 ticks and 10 real seconds, so it is safe for HTTP requests, chunk loading and other threads. `waitFor(condition, ticks)` fails after exactly this number of ticks: use it when the delay itself matters and only client and server ticks can change the condition.

Each tick renders one frame with partial tick 1. Use `context.setFramesPerTick(4)` to check interpolation between ticks.

The game test client suppresses recipe and advancement pop-ups. It is muted: master volume is `0`, so most sounds are never started. New test worlds also disable advancement announcements in chat by default. Recipe unlocks, advancement progress and CheatUtils toasts still work.

**Permanent and disposable game tests**

You are encouraged to add permanent game tests for new features, bug fixes and important behavior that could regress. Keep these tests and reusable examples in `common/gametest/java`. Every `*GameTest.java` file there is a test, no registration is needed. Tests that cannot work on other mod loaders go to `src/gametest/java` of the specific mod loader.

Permanent tests can include checks that require inspecting screenshots, packet logs or other diagnostics. Automate the assertions you can and document what to inspect and what to expect.

Use disposable tests for exploration, debugging and one-off checks. Put a public class implementing `ClientGameTest` in `common/gametest/disposable/MyProbe.java`, in package `com.zergatul.cheatutils.gametest`. The directory is ignored by Git. Only the selected disposable file is compiled. Use a unique class name. If the scenario would be useful for future regression testing, promote it to a permanent test. Otherwise, remove your probe after testing.

**Running game tests**

**Never run two `runClientGameTest` invocations in parallel in the same checkout, even for different tests or mod loaders.** Each launch clears the `build/run/clientGameTest` directory before each launch. A second run can delete the first client's results or fail on locked logs. Before retrying after a timeout or an early return, confirm that the previous Gradle build has finished and its Minecraft client has exited.

For example, piping live Gradle output through PowerShell's `Select-String ... | Select-Object -First 10` can return after ten matches while the build continues. If you need to limit output, capture the full log and filter it after the build finishes.

By default, run the tests relevant to your change individually with `-PgameTest=ClassName`. This works for both permanent and disposable tests. Separate several names with commas, one launch for all of them is much faster. Omit `-PgameTest` to run all registered tests when the user requests the full suite or the scope of the change warrants it.

```powershell
.\gradlew.bat runClientGameTest -PgameTest=FreeCamGameTest
.\gradlew.bat runClientGameTest -PgameTest=MyProbe
```

**Loading optional mods (Fabric only)**

Pass `--fabric.addMods` through Gradle's `--args` to load extra mods for this game test launch only. Use absolute paths to compatible Fabric JARs, including any required dependencies. Separate multiple paths with `;` on Windows or `:` on Linux and macOS.

```powershell
.\gradlew.bat runClientGameTest -PgameTest=FreeCamGameTest "--args=--fabric.addMods C:/mods/sodium.jar"
```

Check the loaded mod list in `logs/latest.log` to confirm the expected mods and versions before drawing conclusions about compatibility.

**Writing game tests**

See `AutoToolGameTest` for world creation, input and rejoining, and `FreeCamGameTest` for diagnostics. The test itself runs on the client thread, but never use world state of the server directly: it belongs to another thread, use `world.getServer().computeOnServer`. Wait for observable conditions with `waitFor`. `pressKey` releases the key before the next tick, so it only works for click-based keys such as attack; for jump, movement and sneak use `holdKeyFor(key, 1)`. Both run ticks, so the server has already handled packets sent by the action when they return. After actions that don't run ticks, such as `runOnClient` or a settings change, call `waitForServerboundPackets()`, which takes one tick. Assert the server's state separately from client prediction. Call `context.restoreAfterTest(settings)` before changing module settings: the runner restores them when the test ends, even if it fails. The runner also restores Minecraft options and frames per tick, and releases held keys. Restore everything else in `finally`, for example scripts saved with `ScriptWorkspace` and static fields.

Create `new GameTestDiagnostics(context, this)`. Wrap assertions and waits in `step(name, action)` **inside** the open world so failures can capture a snapshot and screenshot before disconnect. Use `log(message)`, `record(name, value)` for small JSON values, and `snapshot(name)` for player, camera, screen and crosshair state. Call `screenshot(name)` explicitly for visual checks. Wait for chunks to render first. Screenshots don't advance ticks.

To trace packet order, scope recording to the action and the wait for its effect. Closing the recording stops it even when an assertion fails.

```java
try (var _ = diagnostics.startPacketRecording()) {
    context.getInput().pressKey(options -> options.keyAttack);
}
```

You can also call `startPacketRecording()` and `stopPacketRecording()` explicitly. One recording can be active at a time. Each interval appends to `packets.log` with the test name, player tick (`-` when absent), direction, packet class and selected fields. Bundle contents are indented. The recorder observes CheatUtils client-thread events after earlier handlers. Packets cancelled earlier, sent with event bypass or processed only on Netty are absent. A log entry alone does not confirm delivery.

Gradle prints the result of each test and the results directory under `<mod loader>/build/gametest-results/<class-or-all>/<timestamp>/`, and fails if any test didn't pass. One failed test doesn't stop the rest. When the game or the server hangs for a minute or two, the run fails with stack traces of its threads. Read `results.json`, `logs/latest.log`, any `crash-reports/` and the helper's `diagnostics.jsonl` (one JSON object per line). Open the PNGs under `screenshots/` with an image viewer when checking visuals. The next launch clears `build/run/clientGameTest`, while archived results survive until a clean. Report what the test actually verified and identify any remaining subjective checks such as motion smoothness or input feel.