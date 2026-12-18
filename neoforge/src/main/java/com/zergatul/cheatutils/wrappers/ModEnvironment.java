package com.zergatul.cheatutils.wrappers;

import com.zergatul.cheatutils.Constants;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.internal.versions.neoforge.NeoForgeVersion;

import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.util.List;
import java.util.Locale;

public class ModEnvironment {

    public static final boolean IS_PRODUCTION = FMLEnvironment.production;

    public static String getModLoader() {
        return "NeoForge";
    }

    @SuppressWarnings("UnstableApiUsage")
    public static String getModLoaderVersion() {
        return NeoForgeVersion.getVersion();
    }

    public static String getModVersion() {
        return ModList.get().getModFileById(Constants.MOD_ID).getMods().getFirst().getVersion().toString();
    }

    public static int getModCount() {
        return ModList.get().size();
    }

    public static boolean hasMod(String modId) {
        return ModList.get().getModFileById(modId) != null;
    }

    public static List<String> getModsJars() {
        return ModList.get().getModFiles().stream()
                .map(info -> info.getFile().getFilePath())
                .filter(path -> path.getFileSystem() == FileSystems.getDefault())
                .filter(Files::isRegularFile)
                .filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar"))
                .map(path -> path.toAbsolutePath().normalize().toString())
                .distinct()
                .toList();
    }
}