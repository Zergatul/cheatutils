package com.zergatul.cheatutils.clienttest.modules;

import com.zergatul.cheatutils.clienttest.ClientSession;
import com.zergatul.cheatutils.clienttest.ClientWorld;
import com.zergatul.cheatutils.collections.ImmutableList;
import com.zergatul.cheatutils.configs.modules.EntityEspConfig;
import com.zergatul.cheatutils.configs.modules.EntityEspEntry;
import com.zergatul.cheatutils.modules.esp.entity.EntityEsp;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.AutoClose;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class EntityEspTests {

    @AutoClose
    private final ClientSession session = new ClientSession();

    @AfterEach
    public void cleanup() {
        EntityEsp.INSTANCE.getSettings().set(EntityEspConfig.defaults());
    }

    /** The first entry that draws outline and the first entry that draws overlay can be different. */
    @Test
    public void outlineAndOverlayComeFromDifferentEntries() {
        RemotePlayer target = session.join(0).addPlayer("Target", 3.5, ClientWorld.DEFAULT_Y, 0.5);
        EntityEspEntry outline = entry(Player.class).withDrawOutline(true);
        EntityEspEntry overlay = entry(LivingEntity.class).withDrawOverlay(true);
        EntityEspEntry both = entry(Entity.class).withDrawOutline(true).withDrawOverlay(true);

        setEntries(outline, overlay, both);
        EntityEsp.EntityRenderParameters parameters = EntityEsp.INSTANCE.getEntityRenderParameters(target);
        assertSame(outline, parameters.outlineConfig());
        assertSame(overlay, parameters.overlayConfig());
    }

    @Test
    public void entriesOutOfRangeAndDisabledEntriesAreSkipped() {
        RemotePlayer target = session.join(0).addPlayer("Target", 10.5, ClientWorld.DEFAULT_Y, 0.5);
        EntityEspEntry near = entry(Player.class).withDrawOutline(true).withDrawOverlay(true).withMaxDistance(5);
        EntityEspEntry disabled = entry(LivingEntity.class).withDrawOutline(true).withDrawOverlay(true).withEnabled(false);
        EntityEspEntry outline = entry(Entity.class).withDrawOutline(true);

        setEntries(near, disabled, outline);
        EntityEsp.EntityRenderParameters parameters = EntityEsp.INSTANCE.getEntityRenderParameters(target);
        assertSame(outline, parameters.outlineConfig());
        assertNull(parameters.overlayConfig());

        setEntries(near, disabled);
        assertSame(EntityEsp.EntityRenderParameters.EMPTY, EntityEsp.INSTANCE.getEntityRenderParameters(target));
    }

    private static EntityEspEntry entry(Class<?> type) {
        return EntityEspEntry.defaults(type)
                .withEnabled(true)
                .withDrawOutline(false)
                .withOutlineMethod(1)
                .withDrawOverlay(false);
    }

    private static void setEntries(EntityEspEntry... entries) {
        EntityEsp.INSTANCE.getSettings().set(EntityEspConfig.defaults().withEntries(ImmutableList.from(entries)));
    }
}
