package com.zergatul.cheatutils.webui;

import com.zergatul.cheatutils.configs.ConfigStore;
import com.zergatul.cheatutils.controllers.ScriptsController;
import com.zergatul.cheatutils.modules.scripting.BlockAutomation;
import com.zergatul.cheatutils.scripting.events.BlockPosConsumer;
import com.zergatul.scripting.compiler.InstanceCompilationResult;

public class BlockAutomationCodeApi extends CodeApiBase<BlockPosConsumer> {

    @Override
    public String getRoute() {
        return "block-automation-code";
    }

    @Override
    protected InstanceCompilationResult compile(String code) {
        return ScriptsController.instance.compileBlockAutomation(code);
    }

    @Override
    protected void setCode(String code) {
        ConfigStore.instance.getConfig().blockAutomationConfig.code = code;
    }

    @Override
    protected void setProgram(BlockPosConsumer program) {
        BlockAutomation.instance.setScript(program);
    }
}