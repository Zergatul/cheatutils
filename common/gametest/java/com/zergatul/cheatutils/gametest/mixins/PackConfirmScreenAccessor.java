package com.zergatul.cheatutils.gametest.mixins;

import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl.PackConfirmScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

@Mixin(PackConfirmScreen.class)
public interface PackConfirmScreenAccessor {

    @Accessor("requests")
    List<PackConfirmScreen.PendingRequest> getRequests_Test();
}