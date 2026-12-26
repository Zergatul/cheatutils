package com.zergatul.cheatutils.tests.utility;

import net.minecraft.core.BlockPos;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.storage.WritableLevelData;
import org.jspecify.annotations.NullMarked;

@NullMarked
public class MockWritableLevelData implements WritableLevelData {

    @Override
    public void setSpawn(BlockPos pos, float angle) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void setXSpawn(int x) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void setYSpawn(int y) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void setZSpawn(int z) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void setSpawnAngle(float angle) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int getXSpawn() {
        throw new UnsupportedOperationException();
    }

    @Override
    public int getYSpawn() {
        throw new UnsupportedOperationException();
    }

    @Override
    public int getZSpawn() {
        throw new UnsupportedOperationException();
    }

    @Override
    public float getSpawnAngle() {
        throw new UnsupportedOperationException();
    }

    @Override
    public long getGameTime() {
        throw new UnsupportedOperationException();
    }

    @Override
    public long getDayTime() {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean isThundering() {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean isRaining() {
        throw new UnsupportedOperationException();
    }

    @Override
    public void setRaining(boolean raining) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean isHardcore() {
        throw new UnsupportedOperationException();
    }

    @Override
    public GameRules getGameRules() {
        throw new UnsupportedOperationException();
    }

    @Override
    public Difficulty getDifficulty() {
        return Difficulty.HARD;
    }

    @Override
    public boolean isDifficultyLocked() {
        throw new UnsupportedOperationException();
    }
}