package com.zergatul.cheatutils.common;

import net.minecraft.resources.ResourceLocation;
import org.jspecify.annotations.Nullable;

import java.util.Collection;

public interface WrappedRegistry<T> {
    ResourceLocation getKey(T value);
    T getValue(ResourceLocation id);
    @Nullable ResourceLocation getDefaultKey();
    Collection<T> getValues();

    default T getDefault() {
        return getValue(getDefaultKey());
    }

    default @Nullable T safeParse(String id) {
        ResourceLocation location = ResourceLocation.tryParse(id);
        if (location == null) {
            return null;
        }

        if (location.equals(getDefaultKey())) {
            return null;
        }

        T value = getValue(location);
        if (value == null || getKey(value).equals(getDefaultKey())) {
            return null;
        }

        return value;
    }
}