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

Choose the smallest test that exercises the behavior. Run these Gradle tasks from `fabric` with Java 21. Don't pass `--console=plain`: Loom then regenerates `launch.cfg` without ANSI colors, and IDE run configurations log without colors.

- `test` runs ordinary JUnit tests for logic that can run without Fabric Loader.
- `clientTest` runs JUnit with Fabric Loader and mixins. Use the stripped client and `ClientSession` for controlled ticks, joins, disconnects and dimension changes.
- `runClientGameTest` launches Minecraft in an isolated directory with real rendering, input and an integrated server. Use it for behavior that depends on these systems. When a change would otherwise need an in-game check, try a game test before asking the user to verify it.

Fabric API for 1.21.1 doesn't ship the client game test API. `fabric/src/gametestApi` backports version 4.3.5, which Fabric API for 1.21.11 ships. Its `README.md` lists the differences, such as missing dedicated server support. Write game tests against `com.zergatul.cheatutils.gametest.api`, which has the names and packages of API 6.x used on newer branches and adds the missing 6.x methods, such as `world.getConnection()`, `getServerPlayer()`, `waitForServerboundPackets()`, `getServer().waitFor(...)` and `getInput().lookAt(...)`. Implement its `FabricClientGameTest`. A game test from a newer branch ports by replacing the `net.fabricmc.fabric.api.client.gametest.v1` import prefix with `com.zergatul.cheatutils.gametest.api` and adapting Minecraft APIs to 1.21.1. Screenshot options still come from the Fabric package.

**Default game test worlds**

`context.worldBuilder().create()` starts a singleplayer Superflat world with seed `1`, Survival mode and Normal difficulty. Hardcore, commands, structures and the bonus chest are off. The day and weather cycles are frozen and natural mob spawning is disabled. The respawn radius is `10` blocks. The initial spawn position can vary even with the fixed seed. Place test fixtures relative to the player's actual position. Override defaults before creation with `context.worldBuilder().adjustSettings(...).create()`.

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
try (var recording = diagnostics.startPacketRecording()) {
    context.getInput().pressKey(options -> options.keyAttack);
    world.getConnection().waitForServerboundPackets();
}
```

You can also call `startPacketRecording()` and `stopPacketRecording()` explicitly. One recording can be active at a time. Each interval appends to `packets.log` with the test name, player tick (`-` when absent), direction, packet class and selected fields. Bundle contents are indented. The recorder observes CheatUtils client-thread events after earlier handlers. Packets cancelled earlier, sent with event bypass or processed only on Netty are absent. A log entry alone does not confirm delivery. `waitForServerboundPackets` and `waitForClientboundPackets` send a marker that appears as a `CustomPayloadPacket`.

Gradle prints the results directory under `fabric/build/gametest-results/<class-or-all>/<timestamp>/` even on test failure. Read `logs/latest.log`, any `crash-reports/` and the helper's `diagnostics.jsonl` (one JSON object per line). Open the PNGs under `screenshots/` with an image viewer when checking visuals. The next launch clears `build/run/clientGameTest`, while archived results survive until a clean. Report what the test actually verified and identify any remaining subjective checks such as motion smoothness or input feel.
