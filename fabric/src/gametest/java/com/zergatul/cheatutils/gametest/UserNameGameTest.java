package com.zergatul.cheatutils.gametest;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.services.ProfileResult;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.UserNameConfig;
import com.zergatul.cheatutils.gametest.mixins.MinecraftProfileAccessor;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.utilities.UserName;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * With User Name the client logs in with a replaced name. The integrated server must still recognize the player as the
 * singleplayer owner: owner keeps real UUID, and server stops when owner leaves. Before the fix the player joined as an
 * offline guest, and leaving the world waited forever on "Saving world" screen (this test then hangs on world close).
 * Test client is offline, so the test installs profile fetched for a premium account, it keeps the real name.
 */
public class UserNameGameTest implements FabricClientGameTest {

    private static final String NAME = "CheatUtilsTest";

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        SettingHandle<UserNameConfig> settings = UserName.INSTANCE.getSettings();
        UserNameConfig previous = settings.get();
        CompletableFuture<ProfileResult> previousProfile = context.computeOnClient(mc -> ((MinecraftProfileAccessor) mc).getProfileFuture_Test());
        try {
            settings.set(UserNameConfig.defaults());
            UUID profileId = context.computeOnClient(mc -> {
                GameProfile profile = new GameProfile(mc.getUser().getProfileId(), mc.getUser().getName());
                ((MinecraftProfileAccessor) mc).setProfileFuture_Test(CompletableFuture.completedFuture(new ProfileResult(profile)));
                return profile.id();
            });
            diagnostics.record("profile-id", profileId.toString());
            settings.set(UserNameConfig.defaults().withEnabled(true).withName(NAME));

            try (TestSingleplayerContext world = context.worldBuilder().create()) {
                diagnostics.step("Player with replaced name is singleplayer owner", () -> {
                    String result = world.getServer().computeOnServer(server -> {
                        // Looking up the player by the original UUID would hide the incorrect UUID on failure.
                        ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
                        return player.getGameProfile().name() + " " + player.getUUID() + " " + server.isSingleplayerOwner(player.nameAndId());
                    });
                    diagnostics.record("server-player", result);
                    String expected = NAME + " " + profileId + " true";
                    if (!result.equals(expected)) {
                        throw new AssertionError("Expected \"" + expected + "\", got \"" + result + "\"");
                    }
                });
            }

            // closing the world waits until integrated server stops, it hangs if server doesn't recognize the owner
            diagnostics.log("World closed");
        } finally {
            settings.set(previous);
            context.runOnClient(mc -> ((MinecraftProfileAccessor) mc).setProfileFuture_Test(previousProfile));
        }
    }
}