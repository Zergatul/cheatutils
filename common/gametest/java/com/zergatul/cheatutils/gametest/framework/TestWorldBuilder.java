package com.zergatul.cheatutils.gametest.framework;

import net.minecraft.client.Minecraft;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.WorldLoader;
import net.minecraft.server.WorldStem;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.util.Util;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.WorldDimensions;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.storage.LevelDataAndDimensions;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.PrimaryLevelData;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * Defaults: Superflat, seed 1, Survival, Normal difficulty, commands, structures and bonus chest are off.
 * Time, weather and natural spawning are frozen, player always spawns at the same position.
 */
public final class TestWorldBuilder {

    private final Minecraft mc;
    private final ClientGameTestContext context;
    private final GameLoop loop;

    private ResourceKey<WorldPreset> preset = WorldPresets.FLAT;
    private long seed = 1;
    private boolean structures;
    private GameType gameMode = GameType.SURVIVAL;
    private Difficulty difficulty = Difficulty.NORMAL;
    private boolean allowCommands;
    private Consumer<GameRules> gameRules = rules -> {
        rules.set(GameRules.ADVANCE_TIME, false, null);
        rules.set(GameRules.ADVANCE_WEATHER, false, null);
        rules.set(GameRules.SPAWN_MOBS, false, null);
        rules.set(GameRules.RESPAWN_RADIUS, 0, null);
        rules.set(GameRules.SHOW_ADVANCEMENT_MESSAGES, false, null);
    };

    TestWorldBuilder(Minecraft mc, ClientGameTestContext context, GameLoop loop) {
        this.mc = mc;
        this.context = context;
        this.loop = loop;
    }

    /** One of WorldPresets constants. */
    public TestWorldBuilder preset(ResourceKey<WorldPreset> preset) {
        this.preset = preset;
        return this;
    }

    public TestWorldBuilder seed(long seed) {
        this.seed = seed;
        return this;
    }

    public TestWorldBuilder generateStructures() {
        this.structures = true;
        return this;
    }

    public TestWorldBuilder gameMode(GameType gameMode) {
        this.gameMode = gameMode;
        return this;
    }

    public TestWorldBuilder difficulty(Difficulty difficulty) {
        this.difficulty = difficulty;
        return this;
    }

    public TestWorldBuilder allowCommands() {
        this.allowCommands = true;
        return this;
    }

    /** Applied on top of the test defaults. */
    public TestWorldBuilder gameRules(Consumer<GameRules> action) {
        this.gameRules = this.gameRules.andThen(action);
        return this;
    }

    public TestSingleplayerContext create() {
        TestWorldSave save = TestWorldSave.create(mc, context, loop);
        try {
            load(save.createAccess());
        } catch (Exception e) {
            throw new AssertionError("Cannot create world", e);
        }
        return save.join();
    }

    /** The same steps as in WorldOpenFlows.createFreshLevel, it doesn't allow to set game rules. */
    private void load(LevelStorageSource.LevelStorageAccess access) throws Exception {
        PackRepository packs = ServerPacksSource.createPackRepository(access);
        WorldLoader.InitConfig config = new WorldLoader.InitConfig(
                new WorldLoader.PackConfig(packs, WorldDataConfiguration.DEFAULT, false, false),
                Commands.CommandSelection.INTEGRATED,
                LevelBasedPermissionSet.GAMEMASTER);
        LevelSettings settings = new LevelSettings(
                "Game Test", gameMode, new LevelSettings.DifficultySettings(difficulty, false, false), allowCommands, WorldDataConfiguration.DEFAULT);

        CompletableFuture<WorldStem> future = WorldLoader.load(config, data -> {
            WorldDimensions dimensions = data.datapackWorldRegistries().lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(preset).value().createWorldDimensions();
            WorldDimensions.Complete complete = dimensions.bake(data.datapackDimensions().lookupOrThrow(Registries.LEVEL_STEM));
            return new WorldLoader.DataLoadOutput<>(
                    new LevelDataAndDimensions.WorldDataAndGenSettings(
                            new PrimaryLevelData(settings, complete.specialWorldProperty(), complete.lifecycle()),
                            new WorldGenSettings(new WorldOptions(seed, structures, false), dimensions)),
                    complete.dimensionsRegistryAccess());
        }, WorldStem::new, Util.backgroundExecutor(), mc);
        mc.managedBlock(future::isDone);

        GameRules rules = new GameRules(WorldDataConfiguration.DEFAULT.enabledFeatures());
        gameRules.accept(rules);

        // newWorld = true only adds a delay to the loading screen
        mc.doWorldLoad(access, packs, future.get(), Optional.of(rules), false);
    }
}