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

## Testing Minecraft behavior

Choose the smallest test that exercises the behavior. `test` and `clientTest` exist only on Fabric. `runClientGameTest` works from `fabric`, `forge` and `neoforge`, with the same tests. Use Java 21. Don't pass `--console=plain`: Loom then regenerates `launch.cfg` without ANSI colors, and IDE run configurations log without colors.

- `test` runs ordinary JUnit tests for logic that can run without Fabric Loader.
- `clientTest` runs JUnit with Fabric Loader and mixins. Use the stripped client and `ClientSession` for controlled ticks, joins, disconnects and dimension changes.
- `runClientGameTest` launches Minecraft in an isolated directory with real rendering, input and an integrated server. This is our own framework (`common/gametest/java/com/zergatul/cheatutils/gametest/framework`), not Fabric's or Mojang's GameTest. Use it for behavior that depends on these systems. When a change would otherwise need an in-game check, try a game test before asking the user to verify it.

Tests use the same API on all branches. A game test from a newer branch ports by adapting Minecraft APIs.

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
try (var recording = diagnostics.startPacketRecording()) {
    context.getInput().pressKey(options -> options.keyAttack);
}
```

You can also call `startPacketRecording()` and `stopPacketRecording()` explicitly. One recording can be active at a time. Each interval appends to `packets.log` with the test name, player tick (`-` when absent), direction, packet class and selected fields. Bundle contents are indented. The recorder observes CheatUtils client-thread events after earlier handlers. Packets cancelled earlier, sent with event bypass or processed only on Netty are absent. A log entry alone does not confirm delivery.

Gradle prints the result of each test and the results directory under `<mod loader>/build/gametest-results/<class-or-all>/<timestamp>/`, and fails if any test didn't pass. One failed test doesn't stop the rest. When the game or the server hangs for a minute or two, the run fails with stack traces of its threads. Read `results.json`, `logs/latest.log`, any `crash-reports/` and the helper's `diagnostics.jsonl` (one JSON object per line). Open the PNGs under `screenshots/` with an image viewer when checking visuals. The next launch clears `build/run/clientGameTest`, while archived results survive until a clean. Report what the test actually verified and identify any remaining subjective checks such as motion smoothness or input feel.
