package com.zergatul.cheatutils.tests;

import com.zergatul.cheatutils.blocks.itemuse.ItemSelector;
import com.zergatul.cheatutils.blocks.itemuse.ItemSource;
import com.zergatul.cheatutils.collections.ImmutableList;
import com.zergatul.cheatutils.modules.hacks.CrystalAura;
import com.zergatul.cheatutils.tests.utility.MockLevel;
import com.zergatul.cheatutils.tests.utility.MockPlayer;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class CrystalAuraPlacementTests {

    @BeforeAll
    public static void init() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    public void placementWaitsForBreak() {
        // break attacked or is aiming in this tick
        assertFalse(CrystalAura.canPlace(true, true, true, false, false));
        // nothing to break
        assertTrue(CrystalAura.canPlace(false, true, true, false, false));
        assertTrue(CrystalAura.canPlace(false, false, false, false, false));
    }

    @Test
    public void goodCrystalBlocksPlacement() {
        // Auto-Break disabled, crystal is left for the player
        assertFalse(CrystalAura.canPlace(false, false, true, true, false));
        // break delay
        assertFalse(CrystalAura.canPlace(false, true, false, true, false));
        // crystal age
        assertFalse(CrystalAura.canPlace(false, true, true, true, true));
    }

    @Test
    public void crystalBreakCantAttackDoesNotBlockPlacement() {
        // break was ready, crystal is mature, but calculator found no target: line of sight, crosshair limits
        assertTrue(CrystalAura.canPlace(false, true, true, true, false));
    }

    @Test
    public void offhandIsUsedOnlyForItemUse() {
        MockLevel level = MockLevel.create();
        MockPlayer player = new MockPlayer(level, "Tester");
        player.setItemInHand(InteractionHand.OFF_HAND, crystal());

        ItemSelector selector = new ItemSelector();
        ItemSource crystal = ItemSource.item(Items.END_CRYSTAL);
        assertTrue(selector.isAvailable(player, crystal, ImmutableList.empty(), true));
        assertFalse(selector.isAvailable(player, crystal, ImmutableList.empty(), false));

        player.getInventory().setItem(3, crystal());
        assertTrue(selector.isAvailable(player, crystal, ImmutableList.empty(), false));
    }

    private static ItemStack crystal() {
        // direct holder avoids requiring datapack loading
        return new ItemStack(Holder.direct(Items.END_CRYSTAL));
    }
}