package com.zergatul.cheatutils.scripting.types.nbt;

import com.zergatul.scripting.Getter;
import com.zergatul.scripting.type.CustomType;
import net.minecraft.nbt.IntTag;

@CustomType(name = "IntTag")
public class IntTagWrapper extends TagWrapper {

    private final IntTag inner;

    IntTagWrapper(IntTag tag) {
        this.inner = tag;
    }

    @Getter(name = "value")
    public int getValue() {
        return inner.getAsInt();
    }

    @Override
    public int getIntOr(int defaultValue) {
        return inner.getAsInt();
    }

    @Override
    public long getLongOr(long defaultValue) {
        return inner.getAsInt();
    }

    @Override
    public double getFloatOr(double defaultValue) {
        return inner.getAsInt();
    }

    @Override
    public String toString() {
        return inner.toString();
    }
}