package com.zergatul.cheatutils.configs;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.zergatul.cheatutils.configs.modules.FlyHackConfig;
import com.zergatul.cheatutils.configs.modules.KeyBindingEntry;
import com.zergatul.cheatutils.utils.MathUtils;
import com.zergatul.cheatutils.wrappers.ClassRemapper;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.entity.projectile.Fireball;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;

@NullMarked
public class Migrations {

    public static void run(JsonElement element) {
        migrateFieldsFrom1201(element);
        migration1(element);
        migration2(element);
        migration3(element);
        migration4(element);
        migration5(element);
        migration6(element);
        migration7(element);
        migration8(element);
        migration9(element);
        migration10(element);
        migration11(element);
        migration12(element);
        migration13(element);
        migration14(element);
        migration15(element);
        migration16(element);
    }

    // fields which existed only in versions for 1.20.1
    private static void migrateFieldsFrom1201(JsonElement element) {
        if (!(element instanceof JsonObject root)) {
            return;
        }

        if (root.get("worldMarkersConfig") instanceof JsonObject markers) {
            migrateFont(markers, "fontSize", "antiAliasing", "font");
        }
        if (root.get("entityTitleConfig") instanceof JsonObject title) {
            migrateFont(title, "fontSize", "antiAliasing", "titleFont");
            migrateFont(title, "enchFontSize", "enchAntiAliasing", "enchantmentFont");
        }
        if (root.get("autoAttackConfig") instanceof JsonObject autoAttack) {
            Double extraTicks = getDouble(autoAttack, "extraTicks");
            if (extraTicks != null) {
                autoAttack.addProperty("extraTicksMin", Math.round(extraTicks));
                autoAttack.addProperty("extraTicksMax", Math.round(extraTicks));
                autoAttack.remove("extraTicks");
            }
        }
        if (root.get("schematicaConfig") instanceof JsonObject schematica) {
            renameField(schematica, "showMissingBlockGhosts", "renderBlocks");
            schematica.remove("missingBlockGhostsMaxDistance");
        }
    }

    // font face was hardcoded
    private static void migrateFont(JsonObject config, String sizeField, String antiAliasingField, String target) {
        JsonElement size = config.remove(sizeField);
        JsonElement antiAliasing = config.remove(antiAliasingField);
        if (size != null && !config.has(target)) {
            JsonObject font = new JsonObject();
            font.addProperty("renderer", "AWT");
            font.addProperty("face", "Consolas");
            font.add("size", size);
            if (antiAliasing != null) {
                font.add("antiAliasing", antiAliasing);
            }
            config.add(target, font);
        }
    }

    private static void migration1(JsonElement element) {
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

    private static void migration2(JsonElement element) {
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

    private static void migration3(JsonElement element) {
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

    private static void migration4(JsonElement element) {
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

    private static void migration5(JsonElement element) {
        if (!element.isJsonObject()) {
            return;
        }

        JsonObject root = element.getAsJsonObject();
        migrateBlockEspConfigFields(root);
        migrateEntityEspConfigFields(root);
    }

    private static void migration6(JsonElement element) {
        if (!element.isJsonObject()) {
            return;
        }

        JsonElement config = element.getAsJsonObject().get("killAuraConfig");
        if (config == null || !config.isJsonObject()) {
            return;
        }

        JsonObject killAura = config.getAsJsonObject();
        JsonElement customEntries = killAura.get("customEntries");
        if (customEntries == null || !customEntries.isJsonArray()) {
            return;
        }

        JsonElement oldPriorities = killAura.get("priorities");
        if (oldPriorities == null || !oldPriorities.isJsonArray()) {
            return;
        }

        JsonArray priorities = new JsonArray();
        Set<String> classes = new HashSet<>();
        for (JsonElement item : oldPriorities.getAsJsonArray()) {
            JsonObject entry = migrateKillAuraPriorityEntry(item);
            if (entry == null) {
                continue;
            }

            priorities.add(entry);
            if (entry.has("class")) {
                classes.add(entry.get("class").getAsString());
            }
        }

        for (JsonElement item : customEntries.getAsJsonArray()) {
            JsonObject entry = migrateKillAuraPriorityEntry(item);
            if (entry != null && entry.has("class") && classes.add(entry.get("class").getAsString())) {
                entry.addProperty("enabled", false);
                priorities.add(entry);
            }
        }

        killAura.add("priorities", priorities);
        killAura.remove("customEntries");
    }

    private static void migration7(JsonElement element) {
        if (!element.isJsonObject()) {
            return;
        }

        if (!element.getAsJsonObject().has("entities")) {
            return;
        }

        JsonElement oldEntityEspConfig = element.getAsJsonObject().remove("entities");
        if (!oldEntityEspConfig.isJsonObject()) {
            return;
        }

        JsonObject newEntityEspConfig = new JsonObject();
        element.getAsJsonObject().add("entityEspConfig", newEntityEspConfig);

        if (!oldEntityEspConfig.getAsJsonObject().has("configs")) {
            return;
        }

        JsonElement oldEntries = oldEntityEspConfig.getAsJsonObject().get("configs");
        if (!oldEntries.isJsonArray()) {
            return;
        }

        JsonArray newEntries = new JsonArray();
        newEntityEspConfig.add("entries", newEntries);

        for (JsonElement entry : oldEntries.getAsJsonArray()) {
            if (!entry.isJsonObject()) {
                continue;
            }

            if (entry.getAsJsonObject().has("clazz")) {
                JsonElement value = entry.getAsJsonObject().remove("clazz");
                entry.getAsJsonObject().add("type", value);
            }

            newEntries.add(entry);
        }
    }

    private static void migration8(JsonElement element) {
        if (!element.isJsonObject()) {
            return;
        }

        if (!element.getAsJsonObject().has("blocks")) {
            return;
        }

        JsonElement oldBlockEspConfig = element.getAsJsonObject().remove("blocks");
        if (!oldBlockEspConfig.isJsonObject()) {
            return;
        }

        JsonObject newBlockEspConfig = new JsonObject();
        element.getAsJsonObject().add("blockEspConfig", newBlockEspConfig);

        if (!oldBlockEspConfig.getAsJsonObject().has("configs")) {
            return;
        }

        JsonElement oldEntries = oldBlockEspConfig.getAsJsonObject().get("configs");
        if (!oldEntries.isJsonArray()) {
            return;
        }

        JsonArray newEntries = new JsonArray();
        newBlockEspConfig.add("entries", newEntries);

        for (JsonElement entry : oldEntries.getAsJsonArray()) {
            if (!entry.isJsonObject()) {
                continue;
            }

            newEntries.add(entry);
        }
    }

    private static void migration9(JsonElement element) {
        if (!element.isJsonObject()) {
            return;
        }

        JsonObject root = element.getAsJsonObject();
        JsonElement oldScriptsConfig = root.remove("keyBindingScriptsConfig");
        if (oldScriptsConfig == null || !oldScriptsConfig.isJsonObject()) {
            return;
        }

        JsonElement scripts = oldScriptsConfig.getAsJsonObject().get("scripts");
        if (scripts == null || !scripts.isJsonArray()) {
            return;
        }

        JsonArray bindings = new JsonArray();
        JsonElement oldBindingsConfig = root.get("keyBindingsConfig");
        if (oldBindingsConfig != null && oldBindingsConfig.isJsonObject()) {
            JsonElement value = oldBindingsConfig.getAsJsonObject().get("bindings");
            if (value != null && value.isJsonArray()) {
                bindings = value.getAsJsonArray();
            }
        }

        JsonArray entries = new JsonArray();
        for (JsonElement script : scripts.getAsJsonArray()) {
            if (!script.isJsonObject()) {
                continue;
            }

            JsonElement name = script.getAsJsonObject().get("name");
            if (name == null || !name.isJsonPrimitive() || !name.getAsJsonPrimitive().isString()) {
                continue;
            }

            JsonElement code = script.getAsJsonObject().get("code");
            if (code == null || !code.isJsonPrimitive() || !code.getAsJsonPrimitive().isString()) {
                continue;
            }

            int keyIndex = KeyBindingEntry.UNASSIGNED;
            for (int i = 0; i < Math.min(bindings.size(), KeyBindingEntry.KEYS_COUNT); i++) {
                if (name.equals(bindings.get(i))) {
                    keyIndex = i;
                    break;
                }
            }

            JsonObject entry = new JsonObject();
            entry.add("name", name);
            entry.add("code", code);
            entry.addProperty("keyIndex", keyIndex);
            entries.add(entry);
        }

        JsonObject config = new JsonObject();
        config.add("entries", entries);
        root.add("keyBindingsConfig", config);
    }

    // every root key is now the setting type name in camelCase, these six were named differently
    private static void migration10(JsonElement element) {
        if (!element.isJsonObject()) {
            return;
        }

        JsonObject root = element.getAsJsonObject();
        renameField(root, "aimAssist", "aimAssistConfig");
        renameField(root, "autoTool", "autoToolConfig");
        renameField(root, "blockEntityDistance", "blockEntityDistanceConfig");
        renameField(root, "logoutSpots", "logoutSpotsConfig");
        renameField(root, "monacoEditor", "monacoEditorConfig");
        renameField(root, "stepUp", "stepUpConfig");
    }

    // Kill Aura flat attack settings moved into "attack" InteractionConfig, delayMode became enum
    private static void migration11(JsonElement element) {
        if (!element.isJsonObject()) {
            return;
        }

        JsonElement config = element.getAsJsonObject().get("killAuraConfig");
        if (config == null || !config.isJsonObject()) {
            return;
        }

        JsonObject killAura = config.getAsJsonObject();
        String delayMode = getString(killAura, "delayMode");
        if ("ConstDelay".equals(delayMode)) {
            killAura.addProperty("delayMode", "CONST_DELAY");
        }
        if ("Cooldown".equals(delayMode)) {
            killAura.addProperty("delayMode", "COOLDOWN");
        }

        if (killAura.has("attack")) {
            return;
        }

        String[] oldFields = { "autoRotate", "overrideAttackRange", "maxRange", "maxHorizontalAngle", "maxVerticalAngle", "attackAll" };
        if (Arrays.stream(oldFields).noneMatch(killAura::has)) {
            // not created by previous version, let new defaults apply
            return;
        }

        // fields missing or with unexpected values fall back to defaults of the old config
        JsonObject attack = new JsonObject();
        Boolean autoRotate = getBoolean(killAura, "autoRotate");
        // old auto rotation sent rotation in the same tick as attack
        attack.addProperty("aimMode", autoRotate == null || autoRotate ? "INSTANT" : "NONE");

        Boolean overrideAttackRange = getBoolean(killAura, "overrideAttackRange");
        Double maxRange = getDouble(killAura, "maxRange");
        if (overrideAttackRange != null && overrideAttackRange) {
            attack.addProperty("rangeMode", "STATIC");
            attack.addProperty("staticRange", maxRange != null ? maxRange : 6);
        }

        // null means no limit
        Double maxHorizontalAngle = getDouble(killAura, "maxHorizontalAngle");
        Double maxVerticalAngle = getDouble(killAura, "maxVerticalAngle");
        if (maxHorizontalAngle != null || maxVerticalAngle != null) {
            attack.addProperty("limitAngleFromCrosshair", true);
            attack.addProperty("maxXRotFromCrosshair", maxVerticalAngle != null ? maxVerticalAngle : 180);
            attack.addProperty("maxYRotFromCrosshair", maxHorizontalAngle != null ? maxHorizontalAngle : 180);
        }

        killAura.add("attack", attack);
        // attackAll has no replacement, attacking multiple entities per tick is not supported anymore
        for (String field : oldFields) {
            killAura.remove(field);
        }
    }

    // Schematica flat placement settings moved into "place" InteractionConfig
    private static void migration12(JsonElement element) {
        if (!element.isJsonObject()) {
            return;
        }

        JsonElement config = element.getAsJsonObject().get("schematicaConfig");
        if (config == null || !config.isJsonObject()) {
            return;
        }

        migrateBlockPlacerConfig(config.getAsJsonObject(), "place");
    }

    private static void migration13(JsonElement element) {
        if (!element.isJsonObject()) {
            return;
        }

        JsonElement config = element.getAsJsonObject().get("blockAutomationConfig");
        if (config == null || !config.isJsonObject()) {
            return;
        }

        JsonObject blockAutomation = config.getAsJsonObject();
        migrateBlockPlacerConfig(blockAutomation, "interaction");
        // debug mode was not implemented, it is removed without replacement
        if (blockAutomation.has("interaction")) {
            blockAutomation.remove("debugMode");
        }
    }

    // Villager Roller autoRotate moved into "interaction" InteractionConfig
    private static void migration14(JsonElement element) {
        if (!element.isJsonObject()) {
            return;
        }

        JsonElement config = element.getAsJsonObject().get("villagerRollerConfig");
        if (config == null || !config.isJsonObject()) {
            return;
        }

        JsonObject villagerRoller = config.getAsJsonObject();
        if (villagerRoller.has("interaction") || !villagerRoller.has("autoRotate")) {
            return;
        }

        // ranges were hardcoded close to vanilla, so only rotation is user value
        JsonObject interaction = new JsonObject();
        Boolean autoRotate = getBoolean(villagerRoller, "autoRotate");
        // old auto rotation sent rotation in the same tick as action
        interaction.addProperty("aimMode", autoRotate != null && autoRotate ? "INSTANT" : "NONE");

        villagerRoller.add("interaction", interaction);
        villagerRoller.remove("autoRotate");
    }

    // Crystal Aura rotation, ranges, delays, air place and hotbar mode moved into "place" and "attack" InteractionConfigs
    private static void migration15(JsonElement element) {
        if (!element.isJsonObject()) {
            return;
        }

        JsonElement config = element.getAsJsonObject().get("crystalAuraConfig");
        if (config == null || !config.isJsonObject()) {
            return;
        }

        JsonObject crystalAura = config.getAsJsonObject();
        if (crystalAura.has("place") || crystalAura.has("attack")) {
            return;
        }

        // fields missing or with unexpected values fall back to defaults of the old config
        Boolean autoRotate = getBoolean(crystalAura, "autoRotate");
        // old auto rotation sent rotation in the same tick as action
        String aimMode = autoRotate != null && autoRotate ? "INSTANT" : "NONE";

        JsonObject place = new JsonObject();
        place.addProperty("aimMode", aimMode);
        // old ranges were always applied
        Double placeRange = getDouble(crystalAura, "placeRange");
        place.addProperty("rangeMode", "STATIC");
        place.addProperty("staticRange", placeRange != null ? placeRange : 4.5);
        // old countdown was decremented before placement in the same tick, so delays 0 and 1 both placed every tick
        Double placeDelay = getDouble(crystalAura, "placeDelay");
        int delay = placeDelay != null ? MathUtils.clamp(placeDelay.intValue(), 0, 20) : 1;
        place.addProperty("actionIntervalTicks", Math.max(delay, 1));
        Boolean airPlace = getBoolean(crystalAura, "airPlace");
        place.addProperty("attachToAir", airPlace != null && airPlace);
        // old config replaced unknown mode with silent
        place.addProperty("keepSelectedSlot", !"NORMAL".equals(getString(crystalAura, "hotbarSwitchMode")));
        // old module used only items on hotbar
        place.add("inventoryTransferSlots", new JsonArray());

        JsonObject attack = new JsonObject();
        attack.addProperty("aimMode", aimMode);
        Double breakRange = getDouble(crystalAura, "breakRange");
        attack.addProperty("rangeMode", "STATIC");
        attack.addProperty("staticRange", breakRange != null ? breakRange : 4.5);

        crystalAura.add("place", place);
        crystalAura.add("attack", attack);
        // support placement now shares place action interval, so its delay is dropped
        String[] oldFields = { "autoRotate", "placeRange", "placeDelay", "airPlace", "hotbarSwitchMode", "placeSupportDelay", "breakRange" };
        for (String field : oldFields) {
            crystalAura.remove(field);
        }
    }

    private static void migration16(JsonElement element) {
        if (element instanceof JsonObject root && root.get("flyHackConfig") instanceof JsonObject fly) {
            if (!fly.has("sendExtraTickEndPackets")) {
                fly.addProperty("sendExtraTickEndPackets", true);
            }
            JsonElement enabled = fly.remove("vanillaAntiFlyBypass");
            if (enabled != null && !fly.has("bypassesEnabled")) {
                fly.add("bypassesEnabled", enabled);
            }

            if (!fly.has("speedBlocksPerSecond")) {
                Double speed = getDouble(fly, "flyingSpeed");
                boolean disabled = Boolean.FALSE.equals(getBoolean(fly, "overrideFlyingSpeed"));
                fly.addProperty("speedBlocksPerSecond", disabled || speed == null ?
                        FlyHackConfig.DEFAULT_SPEED : FlyHackConfig.toBlocksPerSecond(speed.floatValue()));
            }
            fly.remove("overrideFlyingSpeed");
            fly.remove("flyingSpeed");
        }
    }

    /**
     * Replaces fields of old {@code BlockPlacerConfig} with {@code InteractionConfig} object
     * @param target name of the {@code InteractionConfig} field
     */
    private static void migrateBlockPlacerConfig(JsonObject config, String target) {
        if (config.has(target)) {
            return;
        }

        String[] oldFields = { "maxRange", "autoSelectSlots", "attachToAir", "useShift", "placementRate", "autoRotate" };
        if (Arrays.stream(oldFields).noneMatch(config::has)) {
            // not created by previous version, let new defaults apply
            return;
        }

        // fields missing or with unexpected values fall back to defaults of the old config
        JsonObject interaction = new JsonObject();
        Boolean autoRotate = getBoolean(config, "autoRotate");
        // old auto rotation sent rotation in the same tick as placement
        interaction.addProperty("aimMode", autoRotate != null && autoRotate ? "INSTANT" : "NONE");

        // old max range was always applied
        Double maxRange = getDouble(config, "maxRange");
        interaction.addProperty("rangeMode", "STATIC");
        interaction.addProperty("staticRange", maxRange != null ? maxRange : 5);

        JsonElement autoSelectSlots = config.get("autoSelectSlots");
        if (autoSelectSlots != null && autoSelectSlots.isJsonArray()) {
            JsonArray slots = new JsonArray();
            for (JsonElement slot : autoSelectSlots.getAsJsonArray()) {
                if (slot.isJsonPrimitive() && slot.getAsJsonPrimitive().isNumber()) {
                    slots.add(slot);
                }
            }
            interaction.add("inventoryTransferSlots", slots);
        }

        Boolean attachToAir = getBoolean(config, "attachToAir");
        if (attachToAir != null) {
            interaction.addProperty("attachToAir", attachToAir);
        }

        // both mean interval between placements in ticks
        Double placementRate = getDouble(config, "placementRate");
        if (placementRate != null) {
            interaction.addProperty("actionIntervalTicks", placementRate);
        }

        config.add(target, interaction);
        // useShift is dropped, planner skips blocks which open menu or change state on click
        for (String field : oldFields) {
            config.remove(field);
        }
    }

    private static @Nullable String getString(JsonObject object, String name) {
        JsonElement value = object.get(name);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() ? value.getAsString() : null;
    }

    private static @Nullable Boolean getBoolean(JsonObject object, String name) {
        JsonElement value = object.get(name);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean() ? value.getAsBoolean() : null;
    }

    private static @Nullable Double getDouble(JsonObject object, String name) {
        JsonElement value = object.get(name);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber() ? value.getAsDouble() : null;
    }

    private static @Nullable JsonObject migrateKillAuraPriorityEntry(JsonElement element) {
        if (!element.isJsonObject()) {
            return null;
        }

        JsonObject oldEntry = element.getAsJsonObject();
        if (oldEntry.has("type")) {
            return oldEntry;
        }
        if (!oldEntry.has("name") || oldEntry.get("name").isJsonNull()) {
            return null;
        }

        String name = oldEntry.get("name").getAsString();
        String className = oldEntry.has("className") && !oldEntry.get("className").isJsonNull() ?
                oldEntry.get("className").getAsString() : null;
        String priority = null;
        if (className == null) {
            switch (name) {
                case "Enemies" -> priority = "ENEMIES";
                case "Enemies w/o Piglins" -> priority = "ENEMIES_WO_PIGLINS";
                case "Players" -> className = ClassRemapper.fromObf(RemotePlayer.class.getName());
                case "Shulker Bullets" -> className = ClassRemapper.fromObf(ShulkerBullet.class.getName());
                case "Fireballs" -> className = ClassRemapper.fromObf(Fireball.class.getName());
                default -> {
                    return null;
                }
            }
        }

        // The priority adapter requires the discriminator to be the first property.
        JsonObject entry = new JsonObject();
        if (className == null) {
            entry.addProperty("type", "predefined");
            entry.addProperty("priority", priority);
        } else {
            entry.addProperty("type", "class");
            entry.addProperty("name", name);
            JsonElement description = oldEntry.get("description");
            if (description != null && !description.isJsonNull()) {
                entry.add("description", description);
            }
            entry.addProperty("class", className);
        }
        entry.addProperty("enabled", oldEntry.has("enabled") && oldEntry.get("enabled").getAsBoolean());
        return entry;
    }

    private static void migrateBlockEspConfigFields(JsonObject root) {
        migrateEspConfigs(root, "blocks", config -> {
            renameField(config, "drawOutline", "drawBoundingBox");
            renameField(config, "outlineWidth", "boundingBoxWidth");
            renameField(config, "outlineColor", "boundingBoxColor");
            renameField(config, "outlineMaxDistance", "boundingBoxMaxDistance");
        });
    }

    private static void migrateEntityEspConfigFields(JsonObject root) {
        migrateEspConfigs(root, "entities", config -> {
            if (config.has("glow")) {
                // we need this check because 'drawOutline' field exists pre- and post-migration
                // and they have different meaning
                renameField(config, "drawOutline", "drawBoundingBox");
                renameField(config, "outlineWidth", "boundingBoxWidth");
                renameField(config, "outlineColor", "boundingBoxColor");
                renameField(config, "outlineMaxDistance", "boundingBoxMaxDistance");
            }

            renameField(config, "glow", "drawOutline");
            renameField(config, "glowColor", "outlineColor");
            renameField(config, "glowMaxDistance", "outlineMaxDistance");
        });
    }

    private static void migrateEspConfigs(JsonObject root, String key, Consumer<JsonObject> migration) {
        if (!root.has(key)) {
            return;
        }

        JsonElement element = root.get(key);
        if (!element.isJsonObject()) {
            return;
        }

        JsonObject group = element.getAsJsonObject();
        if (!group.has("configs")) {
            return;
        }

        element = group.get("configs");
        if (!element.isJsonArray()) {
            return;
        }

        for (JsonElement item : element.getAsJsonArray()) {
            if (!item.isJsonObject()) {
                continue;
            }

            JsonObject config = item.getAsJsonObject();
            migration.accept(config);
        }
    }

    private static void renameField(JsonObject object, String oldName, String newName) {
        JsonElement value = object.remove(oldName);
        if (value != null && !object.has(newName)) {
            object.add(newName, value);
        }
    }
}