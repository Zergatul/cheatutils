package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.calculators.EntityAction;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.VillagerRollerConfig;
import com.zergatul.cheatutils.configs.utility.AimMode;
import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import com.zergatul.cheatutils.gametest.framework.ClientGameTest;
import com.zergatul.cheatutils.gametest.framework.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.framework.TestServerConnection;
import com.zergatul.cheatutils.gametest.framework.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.gametest.utility.PacketRecording;
import com.zergatul.cheatutils.modules.automation.VillagerRoller;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.List;

/**
 * Villager Roller places and breaks a lectern next to a villager until the script sees the second enchanted book.
 * The setup steps (placing the first lectern, choosing the villager, breaking the lectern) are done by the test.
 * The villager has AI, because it must gain and lose the profession, but it can't walk.
 * <p>
 * Inspect {@code packets.log}: every cycle places the lectern, interacts with the villager and mines the lectern.
 * The {@code offers} record shows what the script received.
 */
public class VillagerRollerGameTest implements ClientGameTest {

    /** Accessed on the client thread */
    private final List<Offer> offers = new ArrayList<>();

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        VillagerRoller roller = VillagerRoller.INSTANCE;
        SettingHandle<VillagerRollerConfig> settings = roller.getSettings();
        context.restoreAfterTest(settings);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            TestServerConnection connection = world.getConnection();
            BlockPos lectern = world.getServer().computeOnServer(server -> connection.getServerPlayer().blockPosition().offset(1, 0, -2));
            int villagerId = world.getServer().computeOnServer(server -> {
                ServerLevel level = connection.getServerLevel();
                connection.getServerPlayer().getInventory().setItem(1, new ItemStack(Items.LECTERN, 64));
                connection.getServerPlayer().getInventory().setItem(2, new ItemStack(Items.DIAMOND_AXE));
                Villager villager = EntityType.VILLAGER.create(level);
                villager.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
                villager.setPersistenceRequired();
                villager.setPos(lectern.getX() - 0.5, lectern.getY(), lectern.getZ() + 0.5);
                level.addFreshEntity(villager);
                // Forge 47.1 rebuilds brain of new entity without active activities, so villager would do nothing
                villager.refreshBrain(level);
                return villager.getId();
            });
            connection.waitForChunksRender();
            context.waitFor(mc -> mc.level.getEntity(villagerId) != null);

            diagnostics.step("Set up", () -> {
                settings.set(settings.get().withInteraction(InteractionConfig.defaults().withAimMode(AimMode.INSTANT)));
                context.runOnClient(mc -> {
                    roller.setScript(() -> {
                        offers.add(new Offer(roller.getEnchantmentId(), roller.getLevel(), roller.getPrice()));
                        if (offers.size() == 2) {
                            roller.stop();
                        }
                    });
                    roller.start();
                });
                world.getServer().runOnServer(server -> connection.getServerLevel().setBlock(lectern, Blocks.LECTERN.defaultBlockState(), Block.UPDATE_ALL));
                context.waitFor(mc -> mc.level.getEntity(villagerId) instanceof Villager villager
                        && villager.getVillagerData().getProfession() == VillagerProfession.LIBRARIAN, 600);
                context.waitFor(mc -> roller.getState().equals("SETUP_WAITING_FOR_VILLAGER_INTERACT"));
                context.runOnClient(mc -> EntityAction.INTERACT.perform(mc.gameMode, mc.player, mc.level.getEntity(villagerId)));
                context.waitFor(mc -> roller.getState().equals("SETUP_WAITING_FOR_LECTERN_BREAK"));
            });

            diagnostics.step("Roll until the second enchanted book", () -> {
                try (PacketRecording recording = diagnostics.startPacketRecording()) {
                    world.getServer().runOnServer(server -> connection.getServerLevel().setBlock(lectern, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL));
                    context.waitFor(mc -> !roller.isActive(), 6000);
                }
                diagnostics.record("offers", context.computeOnClient(mc -> List.copyOf(offers)));
                String reason = context.computeOnClient(mc -> roller.getStopReason());
                if (!"Requested by user".equals(reason)) {
                    throw new AssertionError("Villager Roller stopped: " + reason);
                }
                for (Offer offer : context.computeOnClient(mc -> List.copyOf(offers))) {
                    if (!offer.enchantment().startsWith("minecraft:") || offer.level() < 1 || offer.price() < 1) {
                        throw new AssertionError("Unexpected offer: " + offer);
                    }
                }
            });
        } finally {
            context.runOnClient(mc -> {
                roller.stop();
                roller.setScript(null);
            });
        }
    }

    private record Offer(String enchantment, int level, int price) {}
}
