package com.zergatul.cheatutils.tests.utility;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;

import java.util.UUID;

public class MockPlayer extends Player {

    public MockPlayer(MockLevel level, String name) {
        super(level, BlockPos.ZERO, 0, new GameProfile(UUID.randomUUID(), name));
    }

    @Override
    public boolean isSpectator() {
        return false;
    }

    @Override
    public boolean isCreative() {
        return false;
    }
}