package com.zergatul.cheatutils.modules.utilities;

import com.zergatul.cheatutils.Constants;
import com.zergatul.cheatutils.common.LoaderBridge;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.Settings;
import com.zergatul.cheatutils.configs.modules.PrivacyConfig;
import com.zergatul.cheatutils.modules.Module;
import com.zergatul.cheatutils.modules.scripting.Debugging;
import com.zergatul.cheatutils.web.WebApiRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.KeybindContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.level.block.entity.SignText;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

public class Privacy implements Module {

    public static final Privacy INSTANCE = new Privacy();

    private final SettingHandle<PrivacyConfig> settings = Settings.get(PrivacyConfig.class);

    private Privacy() {
        WebApiRegistry.INSTANCE.register("privacy", settings, PrivacyConfig.class);
    }

    public SettingHandle<PrivacyConfig> getSettings() {
        return settings;
    }

    private boolean shouldDisconnectOnTranslationExploit(PrivacyConfig config) {
        return config.disconnectOnTranslationExploit() && !LoaderBridge.INSTANCE.getEnvironment().hasMod(Constants.EXPLOIT_PREVENTER_MOD_ID);
    }

    public boolean shouldDisconnectOnMaliciousResourcePack(PrivacyConfig config) {
        return config.disconnectOnMaliciousResourcePackBehavior() && !LoaderBridge.INSTANCE.getEnvironment().hasMod(Constants.EXPLOIT_PREVENTER_MOD_ID);
    }

    public Component createDisconnectMessage(Component reason) {
        return Component.literal("")
                .append(Component.literal("Privacy Module Protection").withStyle(ChatFormatting.RED))
                .append("\n\n")
                .append(reason);
    }

    public Optional<Component> checkSign(SignText... sides) {
        return checkText(attempts -> {
            for (SignText side : sides) {
                for (int i = 0; i < SignText.LINES; i++) {
                    Component raw = side.getMessages(false).get(i);
                    Component filtered = side.getMessages(true).get(i);
                    collectAttempts(raw, attempts);
                    if (filtered != raw) {
                        collectAttempts(filtered, attempts);
                    }
                }
            }
        });
    }

    public Optional<Component> checkAnvilName(Component name) {
        return checkText(attempts -> collectAttempts(name, attempts));
    }

    private void collectAttempts(Component component, Set<Attempt> attempts) {
        if (component.getContents() instanceof TranslatableContents translatable) {
            for (Object arg : translatable.getArgs()) {
                if (arg instanceof Component child) {
                    collectAttempts(child, attempts);
                }
            }
            attempts.add(new Attempt("Translatable", translatable.getKey()));
        } else if (component.getContents() instanceof KeybindContents keybind) {
            attempts.add(new Attempt("Keybind", keybind.getName()));
        }
        for (Component child : component.getSiblings()) {
            collectAttempts(child, attempts);
        }
    }

    private Optional<Component> checkText(Consumer<Set<Attempt>> scan) {
        PrivacyConfig config = settings.get();
        boolean disconnect = shouldDisconnectOnTranslationExploit(config);
        if (!config.logTranslationExploitDetails() && !disconnect) {
            return Optional.empty();
        }

        Set<Attempt> attempts = new LinkedHashSet<>();
        scan.accept(attempts);
        if (attempts.isEmpty()) {
            return Optional.empty();
        }

        if (config.logTranslationExploitDetails()) {
            for (Attempt attempt : attempts) {
                Debugging.INSTANCE.addMessage(attempt.type + " exploit attempt. Key=" + attempt.key);
            }
        }
        if (!disconnect) {
            return Optional.empty();
        }

        Attempt first = attempts.iterator().next();
        return Optional.of(createDisconnectMessage(Component.empty()
                .append(Component.literal("Server attempted to extract " + first.type.toLowerCase(Locale.ROOT) + " key [").withStyle(ChatFormatting.WHITE))
                .append(Component.literal(first.key).withStyle(ChatFormatting.GREEN))
                .append(Component.literal("]").withStyle(ChatFormatting.WHITE))));
    }

    private record Attempt(String type, String key) {}
}