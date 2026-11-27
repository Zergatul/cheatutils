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

When adding a new module config, refer to [README](README.md#step-3-add-your-configuration-class).

Do not run universal build (or each 3 mod loaders builds) when you have to verify code changes, unless explicitly asked. Verify only single mod loader build/compileJava we are currently working on. If mod loader was not specified, assume Fabric.