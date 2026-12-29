package com.zergatul.cheatutils.clienttest.mixins;

import com.zergatul.mixin.CancellableLiteInject;
import net.minecraft.client.Minecraft;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Minecraft.class)
public abstract class MixinMinecraft {

    @Shadow
    private Thread gameThread;

    /**
     * Returns from the constructor right after {@code Minecraft.instance} is set. The event loop and field initializers
     * are already done; options, services, window, graphics, sound, resources and the Fabric client entrypoint are
     * skipped, so the game directory is never touched.
     */
    @CancellableLiteInject(
            method = "<init>",
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/client/Minecraft;instance:Lnet/minecraft/client/Minecraft;",
                    opcode = Opcodes.PUTSTATIC,
                    shift = At.Shift.AFTER))
    private boolean onInit() {
        // the thread that creates the client is the client thread
        gameThread = Thread.currentThread();
        return true;
    }
}
