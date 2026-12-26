package com.zergatul.cheatutils.scripting.types.nbt;

import com.zergatul.scripting.Getter;
import com.zergatul.scripting.type.CustomType;
import net.minecraft.nbt.DoubleTag;

@CustomType(name = "DoubleTag")
public class DoubleTagWrapper extends TagWrapper {

    private final DoubleTag inner;

    DoubleTagWrapper(DoubleTag tag) {
        this.inner = tag;
    }

    @Getter(name = "value")
    public double getValue() {
        return inner.getAsDouble();
    }

    @Override
    public int getIntOr(int defaultValue) {
        return inner.getAsInt();
    }

    @Override
    public long getLongOr(long defaultValue) {
        return inner.getAsLong();
    }

    @Override
    public double getFloatOr(double defaultValue) {
        return inner.getAsDouble();
    }

    @Override
    public String toString() {
        return inner.toString();
    }
}