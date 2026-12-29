package com.zergatul.cheatutils.clienttest;

import com.zergatul.cheatutils.configs.ConfigWriterQueue;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import org.jspecify.annotations.Nullable;

/**
 * Minimal client for tests in the clientTest source set. They run inside Fabric Loader, so mixins of the mod and
 * of the test mod are applied, but the game is not launched and mod initialization doesn't run.
 * <p>
 * The Minecraft constructor stops right after it publishes the instance (test mixin {@code MixinMinecraft}): options,
 * window, sound, resources and services are never created, and nothing in the game directory is read or written.
 * Tests set the parts they use.
 * <p>
 * Settings start with defaults, tests change them through setting handles; config writes are disabled.
 * <p>
 * Modules and controllers keep {@link Minecraft#getInstance()} in their singletons, so the client must exist before
 * any of them is initialized. Every client test calls {@link #minecraft()} from {@code @BeforeAll}.
 */
public final class ClientTestEnvironment {

    private static @Nullable Minecraft minecraft;

    private ClientTestEnvironment() {}

    /** Creates the client on first call, on the calling thread, which becomes the client thread. */
    public static synchronized Minecraft minecraft() {
        if (minecraft == null) {
            SharedConstants.tryDetectVersion();
            Bootstrap.bootStrap();
            // the constructor returns before it reads game config
            minecraft = new Minecraft(null);
            // Fabric API delays this until mods are initialized, in the part of the constructor that is skipped
            BuiltInRegistries.bootStrap();
            // tests change settings, profile is never loaded and never saved
            ConfigWriterQueue.INSTANCE.disable();
        }
        return minecraft;
    }
}
