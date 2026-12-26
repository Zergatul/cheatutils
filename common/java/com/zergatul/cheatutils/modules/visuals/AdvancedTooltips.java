package com.zergatul.cheatutils.modules.visuals;

import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.common.events.GatherTooltipComponentsEvent;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.Settings;
import com.zergatul.cheatutils.configs.modules.AdvancedTooltipsConfig;
import com.zergatul.cheatutils.modules.Module;
import com.zergatul.cheatutils.web.WebApiRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.LiteralContents;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.List;

public class AdvancedTooltips implements Module {

    public static final AdvancedTooltips INSTANCE = new AdvancedTooltips();

    private final SettingHandle<AdvancedTooltipsConfig> settings = Settings.get(AdvancedTooltipsConfig.class);

    private AdvancedTooltips() {
        Events.GatherTooltipComponents.add(this::onGatherTooltipComponents);

        WebApiRegistry.INSTANCE.register("advanced-tooltips", settings, AdvancedTooltipsConfig.class);
    }

    public SettingHandle<AdvancedTooltipsConfig> getSettings() {
        return settings;
    }

    private void onGatherTooltipComponents(GatherTooltipComponentsEvent event) {
        AdvancedTooltipsConfig config = settings.get();
        handleBeeContainer(config, event);
        handleRepairCost(config, event);
    }

    private void handleBeeContainer(AdvancedTooltipsConfig config, GatherTooltipComponentsEvent event) {
        if (config.beeContainer()) {
            ItemStack itemStack = event.itemStack();
            Item item = itemStack.getItem();
            if (item == Items.BEE_NEST || item == Items.BEEHIVE) {
                int beesCount = 0;
                String honeyLevel = "0";

                CompoundTag blockEntityTag = BlockItem.getBlockEntityData(itemStack);
                if (blockEntityTag != null) {
                    beesCount = blockEntityTag.getList(BeehiveBlockEntity.BEES, Tag.TAG_COMPOUND).size();
                }

                CompoundTag blockStateTag = itemStack.getTagElement(BlockItem.BLOCK_STATE_TAG);
                if (blockStateTag != null) {
                    // can be string or integer, depending on how item was created
                    Tag value = blockStateTag.get(BlockStateProperties.LEVEL_HONEY.getName());
                    if (value != null) {
                        honeyLevel = value.getAsString();
                    }
                }

                event.list().add(MutableComponent.create(new LiteralContents("Bees count: " + beesCount)).withStyle(ChatFormatting.GRAY));
                event.list().add(MutableComponent.create(new LiteralContents("Honey level: " + honeyLevel)).withStyle(ChatFormatting.GRAY));
            }
        }
    }

    private void handleRepairCost(AdvancedTooltipsConfig config, GatherTooltipComponentsEvent event) {
        if (config.repairCost()) {
            ItemStack itemStack = event.itemStack();
            int cost = itemStack.getBaseRepairCost();
            if (cost > 0) {
                event.list().add(MutableComponent.create(new LiteralContents("Repair cost: " + cost)).withStyle(ChatFormatting.GRAY));
            }
        }
    }
}