package com.zergatul.cheatutils.gametest.mixins;

import net.minecraft.network.Connection;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ServerGamePacketListenerImpl.class)
public interface ServerConnectionAccessor {

    @Accessor("connection")
    Connection getConnection_Test();
}