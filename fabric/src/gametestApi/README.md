# fabric-client-gametest-api-v1 backport

Fabric API for Minecraft 1.21.1 doesn't include `fabric-client-gametest-api-v1`. This source set is a modified copy of
version `4.3.5+bfe9fcf43e` from Fabric API for 1.21.11, the version 1.21.11 tests against. The sources come from its
sources jar, with Minecraft names remapped to Mojang names by Loom. They are licensed under the Apache License 2.0, see
`resources/LICENSE-fabric-client-gametest-api-v1`.

The packages and public API are unchanged, so the `com.zergatul.cheatutils.gametest.api` compat layer and the tests
compile against it as on 1.21.11. `gametest-api.gradle` adds it to the `clientGameTest` run as a separate mod. It is
not part of the CheatUtils jar.

Changes for Minecraft 1.21.1:

- Calls to Minecraft classes, fields and methods were adapted to their 1.21.1 names and signatures.
- Mixins with no 1.21.1 counterpart were removed: `gui.ScreenMixin` (no panorama spin setting) and
  `input.MinecraftMixin` (1.21.1 doesn't skip the blit for a minimized window).
- `input.RenderTargetMixin` replaces `input.GlCommandEncoderMixin`, following version 4.1.1 for 1.21.4.
- `util.OptionsVisitor` replaces the `lifecycle.OptionsAccessor` invoker. `Options.FieldAccess` is package-private,
  and Loom applies only the main mod's access widener at compile time.
- Screenshots render into the main render target explicitly and are taken synchronously.
- Waiting for a world to load also waits for `ReceivingLevelScreen`. Later versions merge it into `LevelLoadingScreen`.
- Waiting for chunks only covers chunks the server sends. Unlike 1.21.4 and later, 1.21.1's `ChunkTrackingView` never
  includes the corners of the view square.
- Dedicated servers aren't supported: `TestWorldBuilder.createServer` throws `UnsupportedOperationException`. The
  dedicated server classes and mixins were removed.

Non-obvious changes are marked with `1.21.1 backport` comments.
