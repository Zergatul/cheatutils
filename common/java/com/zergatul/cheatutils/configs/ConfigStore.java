package com.zergatul.cheatutils.configs;

import com.google.gson.*;
import com.mojang.blaze3d.platform.InputConstants;
import com.zergatul.cheatutils.collections.ImmutableList;
import com.zergatul.cheatutils.common.Registries;
import com.zergatul.cheatutils.configs.adapters.*;
import com.zergatul.cheatutils.controllers.*;
import com.zergatul.cheatutils.modules.esp.EntityTitle;
import com.zergatul.cheatutils.modules.esp.LightLevel;
import com.zergatul.cheatutils.modules.scripting.KeyBindings;
import com.zergatul.cheatutils.modules.scripting.StatusOverlay;
import com.zergatul.cheatutils.modules.visuals.WorldMarkers;
import com.zergatul.cheatutils.scripting.ScriptExecutionManager;
import com.zergatul.cheatutils.scripting.ScriptRuntimeFailureHandler;
import com.zergatul.cheatutils.scripting.ScriptType;
import com.zergatul.cheatutils.scripting.workspace.ScriptRef;
import com.zergatul.cheatutils.scripting.workspace.ScriptSaveResult;
import com.zergatul.cheatutils.scripting.workspace.ScriptWorkspace;
import com.zergatul.cheatutils.scripting.workspace.slots.MultiScriptSlot;
import com.zergatul.cheatutils.webui.ConfigHttpServer;
import com.zergatul.cheatutils.wrappers.ClassRemapper;
import com.zergatul.scripting.DiagnosticMessage;
import net.minecraft.world.level.block.state.BlockState;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jspecify.annotations.Nullable;

import java.awt.*;
import java.io.*;
import java.util.ArrayList;
import java.util.List;

public class ConfigStore {

    public static final ConfigStore instance = new ConfigStore();

    private static final long WRITE_FILE_DELAY = 15 * 1_000_000_000L;

    public final Gson gson = new GsonBuilder()
            .setExclusionStrategies(new GsonSkipExcludeStrategy())
            .registerTypeAdapterFactory(new BlockTypeAdapterFactory())
            .registerTypeAdapterFactory(new ItemTypeAdapterFactory())
            .registerTypeAdapterFactory(new KillAuraConfig$PriorityEntryTypeAdapterFactory())
            .registerTypeAdapterFactory(new ClassTypeAdapterFactory())
            .registerTypeAdapter(BlockState.class, new BlockStateTypeAdapter())
            .registerTypeAdapter(Color.class, new ColorTypeAdapter())
            .registerTypeAdapter(ImmutableList.class, new ImmutableListSerializer())
            .setPrettyPrinting()
            .create();

    private final Logger logger = LogManager.getLogger(ConfigStore.class);
    private Config config;
    private File currentFile;

    private ConfigStore() {
        config = new Config();
    }

    public Config getConfig() {
        return config;
    }

    public synchronized void read(File file) {
        Config newConfig = new Config();
        if (file.exists()) {
            Config readCfg = null;
            try {
                BufferedReader reader = new BufferedReader(new FileReader(file));
                JsonElement element = JsonParser.parseReader(reader);
                migration1(element);
                migration2(element);
                migration3(element);
                migration4(element);
                readCfg = gson.fromJson(element, Config.class);
                reader.close();
            } catch (Exception e) {
                logger.error("Cannot read config");
                logger.error(e);
            }

            if (readCfg != null) {
                newConfig = readCfg;
            }
        }

        ScriptExecutionManager.instance.cancelAll();
        currentFile = file;
        config = newConfig;
        onConfigLoaded();
    }

    public synchronized void switchFile(File file) {
        currentFile = file;
        requestWrite();
    }

    public synchronized void createNew(File file) {
        ScriptExecutionManager.instance.cancelAll();
        currentFile = file;
        config = new Config();
        onConfigLoaded();
        requestWrite();
    }

    public void requestWrite() {
        File file = this.currentFile;
        Config config = this.config;
        ConfigWriterQueue.instance.queue(file, WRITE_FILE_DELAY, () -> {
            logger.debug("Saving config to file " + file.getName());
            try {
                BufferedWriter writer = new BufferedWriter(new FileWriter(file));
                gson.toJson(config, writer);
                writer.close();
            }
            catch (Exception e) {
                logger.error("Cannot write config");
                logger.error(e);
            }
        });
    }

    private void onConfigLoaded() {
        LightLevel.instance.onChanged();
        config.blocks.apply();

        // clazz==null can occur after removing mod with custom entities
        config.entities.configs = config.entities.configs.removeIf(c -> c.clazz == null);

        // TODO: use reflection to automatically find ValidatableConfig's?
        config.killAuraConfig.validate();
        config.movementHackConfig.validate();
        config.fastBreakConfig.validate();
        config.elytraHackConfig.validate();
        config.freeCamConfig.validate();
        config.flyHackConfig.validate();
        config.boatHackConfig.validate();
        config.explorationMiniMapConfig.validate();
        config.reachConfig.validate();
        config.lightLevelConfig.validate();
        config.schematicaConfig.validate();
        config.autoBucketConfig.validate();
        config.performanceConfig.validate();
        config.entityTitleConfig.validate();
        config.keyBindingsConfig.validate();
        config.worldMarkersConfig.validate();
        config.autoAttackConfig.validate();
        config.projectilePathConfig.validate();
        config.chatUtilitiesConfig.validate();
        config.areaMineConfig.validate();
        config.hitboxSizeConfig.validate();
        config.coreConfig.validate();
        config.blockEntityDistance.validate();

        config.blocks.refreshMap();

        ConfigHttpServer.instance.onConfigUpdated();
        EntityTitle.instance.onTitleFontChange();
        EntityTitle.instance.onEnchantmentFontChange();
        WorldMarkers.instance.onFontChange();
        StatusOverlay.instance.onFontChange();

        KeyBindings.instance.clear();
        if (config.keyBindingScriptsConfig.scripts.isEmpty()) {
            final String toggleEspName = "Toggle ESP";
            try {
                KeyBindings.instance.add(toggleEspName, "esp.toggle();", false).accept(
                        error -> {
                            throw new IllegalStateException();
                        },
                        diagnostics -> {
                            ScriptRuntimeFailureHandler.instance.reportCompilationFailure(new ScriptRef(ScriptType.KEYBINDING, toggleEspName), diagnostics);
                        },
                        ok -> {});
                //KeyBindings.instance.getKeyMappingByIndex(0).setKey(InputConstants.getKey("key.keyboard.backslash"));
                KeyBindings.instance.assign(0, toggleEspName);
            } catch (Throwable e) {
                ScriptRuntimeFailureHandler.instance.reportInitializationFailure(
                        new ScriptRef(ScriptType.KEYBINDING, toggleEspName), e);
            }

            final String toggleFreeCamName = "Toggle FreeCam";
            try {
                KeyBindings.instance.add(toggleFreeCamName, "freeCam.toggle();", false).accept(
                        error -> {
                            throw new IllegalStateException();
                        },
                        diagnostics -> {
                            ScriptRuntimeFailureHandler.instance.reportCompilationFailure(new ScriptRef(ScriptType.KEYBINDING, toggleFreeCamName), diagnostics);
                        },
                        ok -> {});
                KeyBindings.instance.getKeyMappingByIndex(1).setKey(InputConstants.getKey("key.keyboard.f6"));
                KeyBindings.instance.assign(1, toggleFreeCamName);
            } catch (Throwable e) {
                ScriptRuntimeFailureHandler.instance.reportInitializationFailure(
                        new ScriptRef(ScriptType.KEYBINDING, toggleFreeCamName), e);
            }
        } else {
            ArrayList<KeyBindingScriptsConfig.ScriptEntry> copy = new ArrayList<>(config.keyBindingScriptsConfig.scripts);
            config.keyBindingScriptsConfig.scripts.clear();
            copy.forEach(s -> {
                try {
                    KeyBindings.instance.add(s.name, s.code, true).accept(
                            error -> {
                                throw new IllegalStateException();
                            },
                            diagnostics -> {
                                ScriptRuntimeFailureHandler.instance.reportCompilationFailure(new ScriptRef(ScriptType.KEYBINDING, s.name), diagnostics);
                            },
                            ok -> {});
                } catch (Throwable e) {
                    ScriptRuntimeFailureHandler.instance.reportInitializationFailure(
                            new ScriptRef(ScriptType.KEYBINDING, s.name), e);
                }
            });

            String[] bindings = config.keyBindingsConfig.bindings;
            for (int i = 0; i < KeyBindingsConfig.KeysCount; i++) {
                if (bindings[i] != null) {
                    KeyBindings.instance.assign(i, bindings[i]);
                }
            }
        }

        initializeScript(ScriptType.OVERLAY, null, config.statusOverlayConfig.code);
        initializeScript(ScriptType.BLOCK_AUTOMATION, null, config.blockAutomationConfig.code);
        initializeScript(ScriptType.VILLAGER_ROLLER, null, config.villagerRollerConfig.code);
        initializeScript(ScriptType.EVENTS, null, config.eventsScriptingConfig.code);

        ((MultiScriptSlot) ScriptWorkspace.INSTANCE.get(ScriptType.BLOCK_ESP)).clear();
        if (config.blocks != null && config.blocks.getBlockConfigs() != null) {
            for (BlockEspConfig blockConfig : config.blocks.getBlockConfigs()) {
                if (blockConfig.code != null && blockConfig.code.isBlank()) {
                    blockConfig.code = null;
                }

                if (blockConfig.code != null) {
                    try {
                        String identifier = Registries.BLOCKS.getKey(blockConfig.blocks.stream().findFirst().orElseThrow()).toString();
                        initializeScript(ScriptType.BLOCK_ESP, identifier, blockConfig.code);
                    } catch (Throwable e) {
                        ScriptRuntimeFailureHandler.instance.reportInitializationFailure(new ScriptRef(ScriptType.BLOCK_ESP), e);
                    }
                }
            }
        }

        ((MultiScriptSlot) ScriptWorkspace.INSTANCE.get(ScriptType.ENTITY_ESP)).clear();
        if (config.entities != null && config.entities.configs != null) {
            for (EntityEspConfig entityConfig : config.entities.configs) {
                if (entityConfig.code != null && entityConfig.code.isBlank()) {
                    entityConfig.code = null;
                }

                if (entityConfig.code != null) {
                    try {
                        initializeScript(ScriptType.ENTITY_ESP, ClassRemapper.fromObf(entityConfig.clazz.getName()), entityConfig.code);
                    } catch (Throwable e) {
                        ScriptRuntimeFailureHandler.instance.reportInitializationFailure(new ScriptRef(ScriptType.ENTITY_ESP), e);
                    }
                }
            }
        }
    }

    private void initializeScript(ScriptType type, @Nullable String identifier, @Nullable String code) {
        ScriptRef ref = new ScriptRef(type, identifier);
        try {
            ScriptSaveResult result = ScriptWorkspace.INSTANCE.get(type).init(identifier, code);
            if (!result.isSuccess()) {
                ScriptRuntimeFailureHandler.instance.reportCompilationFailure(ref, result.getDiagnostics());
            }
        } catch (Throwable e) {
            ScriptRuntimeFailureHandler.instance.reportInitializationFailure(ref, e);
        }
    }

    private void migration1(JsonElement element) {
        if (!element.isJsonObject()) {
            return;
        }

        JsonObject root = element.getAsJsonObject();
        if (!root.has("blocks")) {
            return;
        }

        element = root.get("blocks");
        if (!element.isJsonObject()) {
            return;
        }

        JsonObject blocks = element.getAsJsonObject();
        if (!blocks.has("configs")) {
            return;
        }

        element = blocks.get("configs");
        if (!element.isJsonArray()) {
            return;
        }

        JsonArray configs = element.getAsJsonArray();
        for (JsonElement item: configs) {
            if (!item.isJsonObject()) {
                continue;
            }

            JsonObject config = item.getAsJsonObject();
            if (config.has("block")) {
                JsonArray array = new JsonArray();
                array.add(config.get("block"));
                config.add("blocks", array);
                config.remove("block");
            }
        }
    }

    private void migration2(JsonElement element) {
        if (!element.isJsonObject()) {
            return;
        }

        JsonObject root = element.getAsJsonObject();
        if (!root.has("scriptedBlockPlacerConfig")) {
            return;
        }

        JsonElement config = root.get("scriptedBlockPlacerConfig");
        root.remove("scriptedBlockPlacerConfig");
        root.add("blockAutomationConfig", config);
    }

    private void migration3(JsonElement element) {
        if (!element.isJsonObject()) {
            return;
        }

        JsonObject root = element.getAsJsonObject();
        if (!root.has("fogConfig")) {
            return;
        }

        JsonElement config = root.get("fogConfig");
        if (!config.isJsonObject()) {
            return;
        }

        JsonObject fog = config.getAsJsonObject();
        if (fog.has("disableFog")) {
            JsonElement value = fog.remove("disableFog");
            fog.add("enabled", value);
        }
    }

    private void migration4(JsonElement element) {
        if (!element.isJsonObject()) {
            return;
        }

        JsonObject root = element.getAsJsonObject();
        if (!root.has("scriptsConfig")) {
            return;
        }

        JsonElement config = root.get("scriptsConfig");
        if (!config.isJsonObject()) {
            return;
        }

        root.remove("scriptsConfig");
        root.add("keyBindingScriptsConfig", config);
    }
}