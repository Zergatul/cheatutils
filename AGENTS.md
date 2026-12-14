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

## Testing Minecraft behavior on Fabric

Choose the smallest test that exercises the behavior. Run these Gradle tasks from `fabric` with Java 21.

- `test` runs ordinary JUnit tests for logic that can run without Fabric Loader.
- `clientTest` runs JUnit with Fabric Loader and mixins. Use the stripped client and `ClientSession` for controlled ticks, joins, disconnects and dimension changes.
- `runClientGameTest` launches Minecraft in an isolated directory with real rendering, input and an integrated server. Use it for behavior that depends on these systems. When a change would otherwise need an in-game check, try a disposable test before asking the user to verify it.

Fabric API for 1.21.11 ships client game test API 4.3.5. Write game tests against `com.zergatul.cheatutils.gametest.api`, which has the names and packages of API 6.x used on newer branches and adds the missing 6.x methods, such as `world.getConnection()`, `getServerPlayer()`, `waitForServerboundPackets()`, `getServer().waitFor(...)` and `getInput().lookAt(...)`. Implement its `FabricClientGameTest`. A game test from a newer branch ports by replacing the `net.fabricmc.fabric.api.client.gametest.v1` import prefix with `com.zergatul.cheatutils.gametest.api`. Screenshot options still come from the Fabric package.

For a one-off check, put a public class implementing `FabricClientGameTest` in `fabric/src/gametest/disposable/MyProbe.java`, in package `com.zergatul.cheatutils.gametest`. The directory is ignored by Git. Only the selected disposable file is compiled. Use a unique class name and remove your own probe after testing. Keep reusable examples and regression tests in `fabric/src/gametest/java` and register them under `fabric-client-gametest` in `fabric/src/gametest/resources/fabric.mod.json`.

```powershell
.\gradlew.bat runClientGameTest -PgameTest=MyProbe
.\gradlew.bat runClientGameTest -PgameTest=FreeCamGameTest
.\gradlew.bat runClientGameTest
```

The last command runs all registered tests. See `AutoToolGameTest` for world creation, input and rejoining, and `FreeCamGameTest` for diagnostics. Use `context.runOnClient` or `computeOnClient` for client state and `world.getServer().computeOnServer` for server state. Wait for observable conditions with `waitFor`. For actions that need server confirmation, wait for serverbound packets and assert the server's state separately from client prediction. Restore temporary settings when the test ends.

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
