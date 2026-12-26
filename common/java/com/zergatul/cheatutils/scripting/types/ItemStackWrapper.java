package com.zergatul.cheatutils.scripting.types;

import com.zergatul.cheatutils.scripting.types.nbt.CompoundTagWrapper;
import com.zergatul.scripting.Getter;
import com.zergatul.scripting.Lazy;
import com.zergatul.scripting.PropertyDescription;
import com.zergatul.scripting.type.CustomType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

import java.util.ArrayList;
import java.util.List;

@SuppressWarnings("unused")
@CustomType(name = "ItemStack")
public class ItemStackWrapper {

    private final ItemStack inner;
    private final Lazy<EnchantmentWrapper[]> enchantments;
    private final Lazy<String[]> tooltip;

    public ItemStackWrapper(ItemStack inner) {
        this.inner = inner;
        this.enchantments = new Lazy<>(this::getEnchantmentsInternal);
        this.tooltip = new Lazy<>(this::getTooltipInternal);
    }

    @Getter(name = "item")
    public ItemWrapper getItem() {
        return new ItemWrapper(inner.getItem());
    }

    @Getter(name = "count")
    public int getCount() {
        return inner.getCount();
    }

    @Getter(name = "enchantments")
    public EnchantmentWrapper[] getEnchantments() {
        return enchantments.value();
    }

    @Getter(name = "isDamageable")
    public boolean getIsDamageable() {
        return inner.isDamageableItem();
    }

    @PropertyDescription("Remaining durability.")
    @Getter(name = "durability")
    public int getDurability() {
        return inner.getMaxDamage() - inner.getDamageValue();
    }

    @Getter(name = "maxDurability")
    public int getMaxDurability() {
        return inner.getMaxDamage();
    }

    @Getter(name = "isEmpty")
    public boolean getIsEmpty() {
        return inner.isEmpty();
    }

    @PropertyDescription("Maximum stack size.")
    @Getter(name = "stackSize")
    public int getStackSize() {
        return inner.getMaxStackSize();
    }

    @Getter(name = "tooltip")
    public String[] getTooltip() {
        return tooltip.value();
    }

    @Getter(name = "attributeModifiers")
    public AttributeModifier[] getAttributeModifiers() {
        List<AttributeModifier> result = new ArrayList<>();
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            inner.getAttributeModifiers(slot).forEach((attribute, modifier) -> result.add(new AttributeModifier(slot, attribute, modifier)));
        }
        return result.toArray(AttributeModifier[]::new);
    }

    @Getter(name = "nbt")
    public CompoundTagWrapper getNbt() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return new CompoundTagWrapper(new CompoundTag());
        }

        // an empty compound for an empty stack
        return new CompoundTagWrapper(inner.isEmpty() ? new CompoundTag() : inner.save(new CompoundTag()));
    }

    public boolean hasEnchantment(String id) {
        ResourceLocation location = ResourceLocation.tryParse(id);
        if (location == null) {
            return false;
        }
        return EnchantmentHelper.getEnchantments(inner).keySet().stream().anyMatch(enchantment -> location.equals(BuiltInRegistries.ENCHANTMENT.getKey(enchantment)));
    }

    private EnchantmentWrapper[] getEnchantmentsInternal() {
        return EnchantmentWrapper.of(EnchantmentHelper.getEnchantments(inner));
    }

    private String[] getTooltipInternal() {
        List<Component> components = Screen.getTooltipFromItem(Minecraft.getInstance(), inner);
        String[] result = new String[components.size()];
        for (int i = 0; i < result.length; i++) {
            result[i] = components.get(i).getString();
        }
        return result;
    }
}