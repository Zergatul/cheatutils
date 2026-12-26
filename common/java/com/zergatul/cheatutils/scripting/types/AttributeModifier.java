package com.zergatul.cheatutils.scripting.types;

import com.zergatul.scripting.Getter;
import com.zergatul.scripting.type.CustomType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;

@CustomType(name = "AttributeModifier")
public class AttributeModifier {

    private final EquipmentSlot slot;
    private final Attribute attribute;
    private final net.minecraft.world.entity.ai.attributes.AttributeModifier modifier;

    AttributeModifier(EquipmentSlot slot, Attribute attribute, net.minecraft.world.entity.ai.attributes.AttributeModifier modifier) {
        this.slot = slot;
        this.attribute = attribute;
        this.modifier = modifier;
    }

    @Getter(name = "attribute")
    public String getAttribute() {
        return BuiltInRegistries.ATTRIBUTE.getKey(attribute).toString();
    }

    @Getter(name = "id")
    public String getId() {
        return modifier.getId().toString();
    }

    @Getter(name = "operation")
    public String getOperation() {
        return modifier.getOperation().name();
    }

    @Getter(name = "slot")
    public String getSlot() {
        return slot.name();
    }

    @Getter(name = "value")
    public double getValue() {
        return modifier.getAmount();
    }
}