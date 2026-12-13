package com.zergatul.cheatutils.modules.scripting;

import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.common.events.SendChatEvent;
import com.zergatul.cheatutils.configs.ConfigStore;
import com.zergatul.cheatutils.configs.ExecConfig;
import com.zergatul.cheatutils.modules.Module;
import com.zergatul.cheatutils.scripting.AsyncRunnable;
import com.zergatul.cheatutils.scripting.ScriptActivation;
import com.zergatul.cheatutils.scripting.ScriptExecutionManager;
import com.zergatul.cheatutils.scripting.ScriptRuntimeFailureHandler;
import com.zergatul.cheatutils.scripting.ScriptType;
import com.zergatul.cheatutils.scripting.ScriptCompilerRegistry;
import com.zergatul.cheatutils.scripting.workspace.ScriptRef;
import com.zergatul.cheatutils.web.SimpleModuleConfigWebApi;
import com.zergatul.cheatutils.web.WebApiRegistry;
import com.zergatul.scripting.DiagnosticMessage;
import com.zergatul.scripting.compiler.InstanceCompilationResult;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

import java.util.Objects;

public class Exec implements Module {

    public static final Exec instance = new Exec();

    private Exec() {
        Events.SendChat.add(this::onSendChat);

        WebApiRegistry.INSTANCE.register(new WebApi());
    }

    private void onSendChat(SendChatEvent event) {
        if (!ConfigStore.instance.getConfig().execConfig.enabled) {
            return;
        }

        if (!event.getMessage().startsWith(".")) {
            return;
        }

        event.cancel();

        String code = event.getMessage().substring(1);
        InstanceCompilationResult result = ScriptCompilerRegistry.INSTANCE.compile(ScriptType.KEYBINDING, code);
        if (!result.isSuccess()) {
            for (DiagnosticMessage message : Objects.requireNonNull(result.getDiagnostics())) {
                systemMessage(message.message, 0xFFFF8080);
            }
            return;
        }

        try {
            ScriptActivation<AsyncRunnable> activation = new ScriptActivation<>(new ScriptRef(ScriptType.EXEC_CODE), result.getProgram());
            ScriptExecutionManager.instance.execute(() -> activation.execute(activation.program));
        } catch (Throwable e) {
            ScriptRuntimeFailureHandler.instance.reportSynchronous("Exec script failed.", e);
            return;
        }

        systemMessage("OK", 0xFF80FF80);
    }

    private void systemMessage(String message, int color) {
        Minecraft.getInstance().getChatListener().handleSystemMessage(Component.literal(message).withStyle(Style.EMPTY.withColor(color)), false);
    }

    private static final class WebApi extends SimpleModuleConfigWebApi<ExecConfig> {

        public WebApi() {
            super("exec", ExecConfig.class);
        }

        @Override
        protected ExecConfig getConfig() {
            return ConfigStore.instance.getConfig().execConfig;
        }

        @Override
        protected void setConfig(ExecConfig config) {
            ConfigStore.instance.getConfig().execConfig = config;
        }
    }
}