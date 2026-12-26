package com.zergatul.cheatutils.mixins.common;

import com.zergatul.cheatutils.common.Events;
import com.zergatul.mixin.LocalVariable;
import com.zergatul.mixin.ModifyArgument;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketUtils;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// packets are scheduled on the client thread as tasks
@Mixin(PacketUtils.class)
public abstract class MixinPacketUtils {

    @ModifyArgument(
            method = "ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/util/thread/BlockableEventLoop;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/util/thread/BlockableEventLoop;executeIfPossible(Ljava/lang/Runnable;)V"))
    private static Runnable onBeforeHandlePacket(
            Runnable task,
            @LocalVariable(ordinal = 0) Packet<?> packet,
            @LocalVariable(ordinal = 0) PacketListener listener
    ) {
        if (!(listener instanceof ClientGamePacketListener)) {
            return task;
        }
        return () -> {
            if (listener.isAcceptingMessages() && !Events.BeforeHandlePacketClientThread.trigger(listener, packet)) {
                return;
            }
            task.run();
        };
    }
}