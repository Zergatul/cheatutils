package com.zergatul.cheatutils.clienttest.mixins;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;
import java.util.UUID;

@Mixin(ClientPacketListener.class)
public interface ClientPacketListenerAccessor {

    @Accessor("level")
    void setLevel_Test(ClientLevel level);

    @Accessor("levelData")
    void setLevelData_Test(ClientLevel.ClientLevelData levelData);

    @Accessor("playerInfoMap")
    Map<UUID, PlayerInfo> getPlayerInfoMap_Test();
}