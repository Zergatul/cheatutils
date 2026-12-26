package com.zergatul.cheatutils.scripting.types;

import com.zergatul.scripting.Getter;
import com.zergatul.scripting.type.CustomType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.enchantment.Enchantment;

import java.util.Map;

@CustomType(name = "Enchantment")
public class EnchantmentWrapper {

    private final ResourceLocation location;
    private final Enchantment enchantment;
    private final int level;

    public EnchantmentWrapper(ResourceLocation location, Enchantment enchantment, int level) {
        this.location = location;
        this.enchantment = enchantment;
        this.level = level;
    }

    @Getter(name = "id")
    public String getId() {
        return location.toString();
    }

    @Getter(name = "level")
    public int getLevel() {
        return level;
    }

    @Getter(name = "name")
    public String getName() {
        return Component.translatable(enchantment.getDescriptionId()).getString();
    }

    public static EnchantmentWrapper[] of(Map<Enchantment, Integer> enchantments) {
        return enchantments.entrySet().stream()
                .map(entry -> new EnchantmentWrapper(BuiltInRegistries.ENCHANTMENT.getKey(entry.getKey()), entry.getKey(), entry.getValue()))
                .toArray(EnchantmentWrapper[]::new);
    }
}