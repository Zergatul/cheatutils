package com.zergatul.cheatutils.utils;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.jspecify.annotations.Nullable;

public class DamageUtils {

    /** Explosion power, vanilla calls it radius; entities take damage up to twice this distance */
    public static final float END_CRYSTAL_EXPLOSION_RADIUS = 6.0F;

    private static final int NUM_ARMOR_ITEMS = 4; // from CombatRules

    public static float applyReductions(Difficulty difficulty, LivingEntity entity, float damage, DamageSource source) {
        return Reductions.of(difficulty, entity, source).apply(damage);
    }

    // logic from CombatRules.getDamageAfterAbsorb
    public static float getDamageAfterAbsorb(float damage, float totalArmor, float armorToughness) {
        float toughness = CombatRules.BASE_ARMOR_TOUGHNESS + armorToughness / NUM_ARMOR_ITEMS;
        float realArmor = Math.clamp(totalArmor - damage / toughness, totalArmor * CombatRules.MIN_ARMOR_RATIO, CombatRules.MAX_ARMOR);
        float armorFraction = realArmor / CombatRules.ARMOR_PROTECTION_DIVIDER;
        float damageMultiplier = 1.0F - armorFraction;
        return damage * damageMultiplier;
    }

    private static int getDamageProtection(LivingEntity entity, DamageSource source) {
        int damageProtection = 0;
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (!EquipmentSlotGroup.ARMOR.test(slot)) {
                continue;
            }

            ItemStack stack = entity.getItemBySlot(slot);
            ItemEnchantments enchantments = stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);

            for (Holder<Enchantment> holder : enchantments.keySet()) {
                if (holder.is(Enchantments.PROTECTION)) {
                    damageProtection += enchantments.getLevel(holder);
                }
                if (holder.is(Enchantments.FIRE_PROTECTION) && source.is(DamageTypeTags.IS_FIRE)) {
                    damageProtection += 2 * enchantments.getLevel(holder);
                }
                if (holder.is(Enchantments.BLAST_PROTECTION) && source.is(DamageTypeTags.IS_EXPLOSION)) {
                    damageProtection += 2 * enchantments.getLevel(holder);
                }
                if (holder.is(Enchantments.PROJECTILE_PROTECTION) && source.is(DamageTypeTags.IS_PROJECTILE)) {
                    damageProtection += 2 * enchantments.getLevel(holder);
                }
                if (holder.is(Enchantments.FEATHER_FALLING) && source.is(DamageTypeTags.IS_FALL)) {
                    damageProtection += 3 * enchantments.getLevel(holder);
                }
            }
        }

        return damageProtection;
    }

    /**
     * Damage reductions of one entity for one damage source. Entity state is read once, applying reductions is only
     * arithmetic. Later changes of armor or effects are not seen.
     */
    public static final class Reductions {

        /** {@code null} when damage doesn't scale with difficulty */
        private final @Nullable Difficulty difficulty;
        private final float armor;
        private final float armorToughness;
        /** Resistance level, 0 when entity doesn't have it or damage bypasses it */
        private final int resistance;
        /** Protection from enchantments, -1 when damage bypasses it */
        private final int protection;

        private Reductions(@Nullable Difficulty difficulty, float armor, float armorToughness, int resistance, int protection) {
            this.difficulty = difficulty;
            this.armor = armor;
            this.armorToughness = armorToughness;
            this.resistance = resistance;
            this.protection = protection;
        }

        public static Reductions of(Difficulty difficulty, LivingEntity entity, DamageSource source) {
            boolean scales = source.scalesWithDifficulty() && entity instanceof Player;

            // TODO: what if server has plugin that hides enchantments? add option to "assume" some enchantments on all players?
            float armor = entity.getArmorValue();
            float armorToughness = (float) entity.getAttributeValue(Attributes.ARMOR_TOUGHNESS);

            int resistance = 0;
            int protection = -1;
            if (!source.is(DamageTypeTags.BYPASSES_EFFECTS)) {
                // for non-LocalPlayer entities we will not have effects
                MobEffectInstance effect = entity.getEffect(MobEffects.DAMAGE_RESISTANCE);
                if (effect != null && !source.is(DamageTypeTags.BYPASSES_RESISTANCE)) {
                    // amplifier is never negative
                    resistance = effect.getAmplifier() + 1;
                }

                if (!source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
                    protection = getDamageProtection(entity, source);
                }
            }

            return new Reductions(scales ? difficulty : null, armor, armorToughness, resistance, protection);
        }

        public float apply(float damage) {
            if (difficulty != null) {
                switch (difficulty) {
                    case PEACEFUL -> { return 0; }
                    case EASY -> damage = Math.min(damage / 2 + 1, damage);
                    case HARD -> damage *= 1.5f;
                }
            }

            damage = getDamageAfterAbsorb(damage, armor, armorToughness);

            if (resistance > 0) {
                damage = Math.max(0, damage * (1 - (resistance * 0.2f)));
            }

            if (protection >= 0) {
                damage = CombatRules.getDamageAfterMagicAbsorb(damage, protection);
            }

            return Math.max(0, damage);
        }
    }
}