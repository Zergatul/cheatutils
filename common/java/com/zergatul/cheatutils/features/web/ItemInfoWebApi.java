package com.zergatul.cheatutils.features.web;

import com.zergatul.cheatutils.common.Registries;
import com.zergatul.cheatutils.web.WebApiBase;
import com.zergatul.cheatutils.web.WebApiRegistry;

import java.util.Objects;

public class ItemInfoWebApi extends WebApiBase {

    public static final ItemInfoWebApi INSTANCE = new ItemInfoWebApi();

    private ItemInfoWebApi() {
        WebApiRegistry.INSTANCE.register(this);
    }

    @Override
    public String getRoute() {
        return "item-info";
    }

    @Override
    public String get() {
        return gson.toJson(Registries.ITEMS.getValues().stream().filter(Objects::nonNull).toArray());
    }
}