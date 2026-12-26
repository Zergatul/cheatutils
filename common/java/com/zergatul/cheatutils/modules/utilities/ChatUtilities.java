package com.zergatul.cheatutils.modules.utilities;

import com.google.common.collect.MapMaker;
import com.zergatul.cheatutils.concurrent.ClientTickEndExecutor;
import com.zergatul.cheatutils.configs.*;
import com.zergatul.cheatutils.configs.modules.ChatUtilitiesConfig;
import com.zergatul.cheatutils.modules.Module;
import com.zergatul.cheatutils.web.WebApiRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;

public class ChatUtilities implements Module {

    public static final ChatUtilities INSTANCE = new ChatUtilities();

    private final SettingHandle<ChatUtilitiesConfig> settings = Settings.get(ChatUtilitiesConfig.class);
    // weak keys are compared by identity, chat keeps using the same component instance for the message
    private final Map<Component, LocalDateTime> messageTimeMap = new MapMaker().weakKeys().makeMap();
    private DateTimeFormatter formatter;

    private ChatUtilities() {
        settings.onChanged(this::onConfigChanged);

        WebApiRegistry.INSTANCE.register("chat-utilities", settings, ChatUtilitiesConfig.class);

        initFormatter(settings.get());
    }

    public SettingHandle<ChatUtilitiesConfig> getSettings() {
        return settings;
    }

    public void onMessageCreated(Component content) {
        messageTimeMap.put(content, LocalDateTime.now());
    }

    public Component onMessageUpdate(Component content) {
        LocalDateTime time = messageTimeMap.get(content);
        if (time == null) {
            return content;
        }

        ChatUtilitiesConfig config = ChatUtilities.INSTANCE.getSettings().get();
        if (config.showTime() && formatter != null) {
            return Component.literal("") // to keep Style.EMPTY for chat message
                    .append(Component.literal(time.format(formatter)).withStyle(Style.EMPTY.withColor(0xFF808080)))
                    .append(Component.literal(" "))
                    .append(content);
        } else {
            return content;
        }
    }

    private void onConfigChanged(ChatUtilitiesConfig prev, ChatUtilitiesConfig curr) {
        ClientTickEndExecutor.INSTANCE.execute(() -> {
            initFormatter(curr);
            Minecraft.getInstance().gui.getChat().rescaleChat();
        });
    }

    private void initFormatter(ChatUtilitiesConfig config) {
        if (config.showTime()) {
            formatter = DateTimeFormatter.ofPattern(config.timeFormat());
        } else {
            formatter = null;
        }
    }
}