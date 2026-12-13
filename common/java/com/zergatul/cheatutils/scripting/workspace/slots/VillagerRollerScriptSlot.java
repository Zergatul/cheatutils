package com.zergatul.cheatutils.scripting.workspace.slots;

import com.zergatul.cheatutils.configs.ConfigStore;
import com.zergatul.cheatutils.modules.automation.VillagerRoller;
import com.zergatul.cheatutils.scripting.ScriptType;
import com.zergatul.cheatutils.scripting.ScriptCompilerRegistry;
import com.zergatul.scripting.compiler.InstanceCompilationResult;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

@NullMarked
public class VillagerRollerScriptSlot extends SingleScriptSlot {

    public VillagerRollerScriptSlot() {
        super(ScriptType.VILLAGER_ROLLER);
    }

    @Override
    protected void updateConfigCode(@Nullable String code) {
        ConfigStore.instance.getConfig().villagerRollerConfig.code = code;
    }

    @Override
    protected InstanceCompilationResult compileScript(String code) {
        return ScriptCompilerRegistry.INSTANCE.compile(ScriptType.VILLAGER_ROLLER, code);
    }

    @Override
    protected <T> void applyScript(@Nullable T program) {
        VillagerRoller.instance.setScript((Runnable) program);
    }
}