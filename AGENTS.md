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

### Testing Minecraft behavior on Fabric

Choose the smallest test that exercises the behavior. Run these Gradle tasks from `fabric` with Java 25. Don't pass `--console=plain`: Loom then regenerates `launch.cfg` without ANSI colors, and IDE run configurations log without colors.

- `test` runs ordinary JUnit tests for logic that can run without Fabric Loader.
- `clientTest` runs JUnit with Fabric Loader and mixins. Use the stripped client and `ClientSession` for controlled ticks, joins, disconnects and dimension changes.
- `runClientGameTest` launches Minecraft in an isolated directory with real rendering, input and an integrated server. Use it for behavior that depends on these systems. When a change would otherwise need an in-game check, try a game test before asking the user to verify it.

**Default game test worlds**

`context.worldBuilder().create()` starts a singleplayer Superflat world with seed `1`, Survival mode and Normal difficulty. Hardcore, commands, structures and the bonus chest are off. The day and weather cycles are frozen and natural mob spawning is disabled. The respawn radius is `0` blocks. Place test fixtures relative to the player's actual position. Override defaults before creation with `context.worldBuilder().adjustSettings(...).create()`.

The game test client suppresses recipe and advancement pop-ups. New test worlds also disable advancement announcements in chat by default. Recipe unlocks, advancement progress and CheatUtils toasts still work.

**Permanent and disposable game tests**

You are encouraged to add permanent game tests for new features, bug fixes and important behavior that could regress. Keep these tests and reusable examples in `fabric/src/gametest/java` and register them under `fabric-client-gametest` in `fabric/src/gametest/resources/fabric.mod.json`.

Permanent tests can include checks that require inspecting screenshots, packet logs or other diagnostics. Automate the assertions you can and document what to inspect and what to expect.

Use disposable tests for exploration, debugging and one-off checks. Put a public class implementing `FabricClientGameTest` in `fabric/src/gametest/disposable/MyProbe.java`, in package `com.zergatul.cheatutils.gametest`. The directory is ignored by Git. Only the selected disposable file is compiled. Use a unique class name. If the scenario would be useful for future regression testing, promote it to a permanent test. Otherwise, remove your probe after testing.

**Running game tests**

**Never run two `runClientGameTest` invocations in parallel in the same checkout, even for different tests.** Loom clears the shared `build/run/clientGameTest` directory before each launch. A second run can delete the first client's world or fail on locked logs. Before retrying after a timeout or an early return, confirm that the previous Gradle build has finished and its Minecraft client has exited.

For example, piping live Gradle output through PowerShell's `Select-String ... | Select-Object -First 10` can return after ten matches while the build continues. If you need to limit output, capture the full log and filter it after the build finishes.

By default, run the tests relevant to your change individually with `-PgameTest=ClassName`. This works for both permanent and disposable tests. Omit `-PgameTest` to run all registered tests when the user requests the full suite or the scope of the change warrants it.

```powershell
.\gradlew.bat runClientGameTest -PgameTest=FreeCamGameTest
.\gradlew.bat runClientGameTest -PgameTest=MyProbe
```

**Loading optional mods**

Pass `--fabric.addMods` through Gradle's `--args` to load extra mods for this game test launch only. Use absolute paths to compatible Fabric JARs, including any required dependencies. Separate multiple paths with `;` on Windows or `:` on Linux and macOS.

```powershell
.\gradlew.bat runClientGameTest -PgameTest=FreeCamGameTest "--args=--fabric.addMods C:/mods/sodium.jar"
```

Check the loaded mod list in `logs/latest.log` to confirm the expected mods and versions before drawing conclusions about compatibility.

**Writing game tests**

See `AutoToolGameTest` for world creation, input and rejoining, and `FreeCamGameTest` for diagnostics. Use `context.runOnClient` or `computeOnClient` for client state and `world.getServer().computeOnServer` for server state. Wait for observable conditions with `waitFor`. `pressKey` releases the key before the next tick, so it only works for click-based keys such as attack; for jump, movement and sneak use `holdKeyFor(key, 1)`. For actions that need server confirmation, wait for serverbound packets and assert the server's state separately from client prediction. Restore temporary settings when the test ends.

Create `new GameTestDiagnostics(context, this)` on the game test thread. Wrap assertions and waits in `step(name, action)` **inside** the open world so failures can capture a snapshot and screenshot before disconnect. Use `log(message)`, `record(name, value)` for small JSON values, and `snapshot(name)` for player, camera, screen and crosshair state. Call `screenshot(name)` explicitly for visual checks. Wait for chunks to render first and take screenshots outside timing-sensitive measurements because capture can advance ticks.

To trace packet order, scope recording to the action and the wait for its effect. Closing the recording stops it even when an assertion fails.

```java
try (var _ = diagnostics.startPacketRecording()) {
    context.getInput().pressKey(options -> options.keyAttack);
    world.getConnection().waitForServerboundPackets();
}
```

You can also call `startPacketRecording()` and `stopPacketRecording()` explicitly. One recording can be active at a time. Each interval appends to `packets.log` with the test name, player tick (`-` when absent), direction, packet class and selected fields. Bundle contents are indented. The recorder observes CheatUtils client-thread events after earlier handlers. Packets cancelled earlier, sent with event bypass or processed only on Netty are absent. A log entry alone does not confirm delivery.

Gradle prints the results directory under `fabric/build/gametest-results/<class-or-all>/<timestamp>/` even on test failure. Read `logs/latest.log`, any `crash-reports/` and the helper's `diagnostics.jsonl` (one JSON object per line). Open the PNGs under `screenshots/` with an image viewer when checking visuals. The next launch clears `build/run/clientGameTest`, while archived results survive until a clean. Report what the test actually verified and identify any remaining subjective checks such as motion smoothness or input feel.