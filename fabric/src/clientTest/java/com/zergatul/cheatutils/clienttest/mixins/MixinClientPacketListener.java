package com.zergatul.cheatutils.clienttest.mixins;

import com.zergatul.mixin.CancellableLiteInject;
import net.minecraft.client.ClientClockManager;
import net.minecraft.client.multiplayer.ClientPacketListener;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientPacketListener.class)
public abstract class MixinClientPacketListener {

    @Shadow
    @Final
    @Mutable
    private ClientClockManager clockManager;

    /**
     * Returns from the constructor once profile, registries and enabled features are set. Advancements, command
     * suggestions, debug subscribers and chat restore need parts of the client that don't exist in tests.
     */
    @CancellableLiteInject(
            method = "<init>",
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/client/multiplayer/ClientPacketListener;enabledFeatures:Lnet/minecraft/world/flag/FeatureFlagSet;",
                    opcode = Opcodes.PUTFIELD,
                    shift = At.Shift.AFTER))
    private boolean onInit() {
        // level time
        clockManager = new ClientClockManager();
        return true;
    }
}