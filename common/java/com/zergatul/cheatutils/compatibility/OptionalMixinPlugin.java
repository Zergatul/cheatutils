package com.zergatul.cheatutils.compatibility;

import com.zergatul.cheatutils.Constants;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.service.MixinService;

import java.io.IOException;
import java.util.List;
import java.util.Set;

public abstract class OptionalMixinPlugin implements IMixinConfigPlugin {

    private final Logger logger = LogManager.getLogger(OptionalMixinPlugin.class);
    private volatile Boolean isEnabled;

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        // 1.20.1: log4j doesn't have Lazy, detection result doesn't change, so it is fine to run it twice
        Boolean value = isEnabled;
        if (value == null) {
            isEnabled = value = isEnabled();
        }
        return value;
    }

    // below overrides are still required for Forge/NeoForge
    @Override
    public void onLoad(String mixinPackage) {}

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}

    protected abstract String getModName();
    protected abstract String getDetectionClassName();

    private boolean isEnabled() {
        try {
            MixinService.getService().getBytecodeProvider().getClassNode(getDetectionClassName());
            logger.info("{} detected, applying {} mixins", getModName(), Constants.MOD_ID);
            return true;
        } catch (ClassNotFoundException | IOException e) {
            return false;
        }
    }
}