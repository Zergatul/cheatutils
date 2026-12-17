package com.zergatul.cheatutils.mixins.forge;

import com.mojang.blaze3d.platform.InputConstants;
import com.zergatul.cheatutils.modules.hacks.InvMove;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.client.extensions.IForgeKeyMapping;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = KeyMapping.class, remap = false)
public abstract class MixinKeyMapping implements IForgeKeyMapping {

    // 1.21.1: Forge 52 has no IForgeKeyMapping.isActive(), isActiveAndMatches checks the context directly
    @Override
    public boolean isActiveAndMatches(InputConstants.Key keyCode) {
        if (InvMove.instance.shouldIgnoreForgeKeyContext((KeyMapping) (Object) this)) {
            return keyCode != InputConstants.UNKNOWN && keyCode.equals(this.getKey());
        } else {
            return IForgeKeyMapping.super.isActiveAndMatches(keyCode);
        }
    }

    @Override
    public boolean isConflictContextAndModifierActive() {
        if (InvMove.instance.shouldIgnoreForgeKeyContext((KeyMapping) (Object) this)) {
            return true;
        } else {
            return IForgeKeyMapping.super.isConflictContextAndModifierActive();
        }
    }
}