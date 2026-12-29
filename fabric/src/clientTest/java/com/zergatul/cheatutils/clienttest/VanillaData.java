package com.zergatul.cheatutils.clienttest;

import net.minecraft.client.multiplayer.ClientRegistryLayer;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.LayeredRegistryAccess;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentInitializers;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.server.RegistryLayer;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.packs.resources.CloseableResourceManager;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.tags.TagLoader;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Registries a client gets from a vanilla server: datapack registries with their tags, tags of built-in registries
 * and default item components. Loaded once per JVM from the vanilla datapack in the Minecraft jar, the same way
 * the server loads a world; built-in registry tags and item components are global, so they can't be loaded twice.
 * <p>
 * Client gets only synchronized registries from the server, here it has every world registry.
 */
public final class VanillaData {

    private static RegistryAccess.@Nullable Frozen registryAccess;

    private VanillaData() {}

    public static synchronized RegistryAccess.Frozen registryAccess() {
        if (registryAccess == null) {
            ClientTestEnvironment.minecraft();
            registryAccess = load();
        }
        return registryAccess;
    }

    private static RegistryAccess.Frozen load() {
        PackRepository packs = ServerPacksSource.createVanillaTrustedRepository();
        packs.reload();
        packs.setSelected(List.of("vanilla"));
        try (CloseableResourceManager resources = new MultiPackResourceManager(PackType.SERVER_DATA, packs.openAllSelected())) {
            // same order as WorldLoader
            LayeredRegistryAccess<RegistryLayer> layers = RegistryLayer.createRegistryAccess();
            List<Registry.PendingTags<?>> staticTags = TagLoader.loadTagsForExistingRegistries(resources, layers.getLayer(RegistryLayer.STATIC));
            List<HolderLookup.RegistryLookup<?>> context = TagLoader.buildUpdatedLookups(layers.getAccessForLoading(RegistryLayer.WORLDGEN), staticTags);
            RegistryAccess.Frozen world = RegistryDataLoader.load(resources, context, RegistryDataLoader.WORLDGEN_REGISTRIES, Runnable::run).join();
            staticTags.forEach(Registry.PendingTags::apply);

            RegistryAccess.Frozen access = ClientRegistryLayer.createRegistryAccess()
                    .replaceFrom(ClientRegistryLayer.REMOTE, world)
                    .compositeAccess();
            BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(access).forEach(DataComponentInitializers.PendingComponents::apply);
            return access;
        }
    }
}