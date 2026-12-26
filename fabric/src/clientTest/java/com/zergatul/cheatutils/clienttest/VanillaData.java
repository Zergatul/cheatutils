package com.zergatul.cheatutils.clienttest;

import net.minecraft.client.multiplayer.ClientRegistryLayer;
import net.minecraft.core.Holder;
import net.minecraft.core.LayeredRegistryAccess;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.server.RegistryLayer;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.packs.resources.CloseableResourceManager;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.tags.TagKey;
import net.minecraft.tags.TagManager;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.world.level.block.Blocks;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

/**
 * Registries a client gets from a vanilla server: datapack registries with their tags and tags of built-in registries. Loaded once per JVM from the vanilla datapack in the Minecraft jar, the same way
 * the server loads a world; built-in registry tags are global, so they can't be loaded twice.
 * <p>
 * Client gets only synchronized registries from the server, here it has every world registry.
 */
public final class VanillaData {

    private static @Nullable LayeredRegistryAccess<ClientRegistryLayer> registryAccess;

    private VanillaData() {}

    public static synchronized LayeredRegistryAccess<ClientRegistryLayer> registryAccess() {
        if (registryAccess == null) {
            ClientTestEnvironment.minecraft();
            registryAccess = load();
        }
        return registryAccess;
    }

    private static LayeredRegistryAccess<ClientRegistryLayer> load() {
        PackRepository packs = new PackRepository(new ServerPacksSource());
        packs.reload();
        packs.setSelected(List.of("vanilla"));
        try (CloseableResourceManager resources = new MultiPackResourceManager(PackType.SERVER_DATA, packs.openAllSelected())) {
            // same order as WorldLoader
            LayeredRegistryAccess<RegistryLayer> layers = RegistryLayer.createRegistryAccess();
            RegistryAccess.Frozen world = RegistryDataLoader.load(resources, layers.getAccessForLoading(RegistryLayer.WORLDGEN), RegistryDataLoader.WORLDGEN_REGISTRIES);
            RegistryAccess.Frozen all = layers.replaceFrom(RegistryLayer.WORLDGEN, world).compositeAccess();
            TagManager tags = new TagManager(all);
            tags.reload(CompletableFuture::completedFuture, resources, InactiveProfiler.INSTANCE, InactiveProfiler.INSTANCE, Runnable::run, Runnable::run).join();
            tags.getResult().forEach(result -> bindTags(all, result));
            Blocks.rebuildCache();

            return ClientRegistryLayer.createRegistryAccess()
                    .replaceFrom(ClientRegistryLayer.REMOTE, world);
        }
    }

    // same as ReloadableServerResources.updateRegistryTags
    private static <T> void bindTags(RegistryAccess registries, TagManager.LoadResult<T> result) {
        Map<TagKey<T>, List<Holder<T>>> tags = result.tags().entrySet().stream()
                .collect(Collectors.toUnmodifiableMap(entry -> TagKey.create(result.key(), entry.getKey()), entry -> List.copyOf(entry.getValue())));
        registries.registryOrThrow(result.key()).bindTags(tags);
    }
}