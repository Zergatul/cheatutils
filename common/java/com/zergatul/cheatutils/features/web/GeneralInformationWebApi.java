package com.zergatul.cheatutils.features.web;

import com.zergatul.cheatutils.ModMain;
import com.zergatul.cheatutils.web.WebApiBase;
import com.zergatul.cheatutils.web.WebApiRegistry;
import com.zergatul.cheatutils.wrappers.ModEnvironment;
import net.minecraft.SharedConstants;

public class GeneralInformationWebApi extends WebApiBase {

    public static final GeneralInformationWebApi INSTANCE = new GeneralInformationWebApi();

    private GeneralInformationWebApi() {
        WebApiRegistry.INSTANCE.register(this);
    }

    @Override
    public String getRoute() {
        return "general-information";
    }

    @Override
    public String get() throws Throwable {
        String gameVersion = "Minecraft: " + SharedConstants.getCurrentVersion().name();
        String modLoaderVersion = ModEnvironment.getModLoader() + ": " + ModEnvironment.getModLoaderVersion();
        String modVersion = ModMain.MODID + ": " + ModEnvironment.getModVersion();
        String modCount = "Mods: " + ModEnvironment.getModCount();
        Response response = new Response(gameVersion, modLoaderVersion, modVersion, modCount);
        return gson.toJson(response);
    }

    public record Response(String gameVersion, String modLoaderVersion, String modVersion, String modCount) {}
}