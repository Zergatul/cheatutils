package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.calculators.EntityAction;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.gametest.utility.PacketRecording;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;

/**
 * {@link EntityAction#INTERACT}, which Villager Roller uses, opens trades with a farmer villager.
 * <p>
 * Inspect {@code packets.log}: {@code INTERACT_AT}, then {@code INTERACT}, then a swing.
 * The {@code merchant} screenshot shows the trading screen with the farmer's trades.
 */
public class EntityActionGameTest implements FabricClientGameTest {

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            TestServerConnection connection = world.getConnection();
            int villagerId = world.getServer().computeOnServer(server -> {
                ServerLevel level = connection.getServerLevel();
                BlockPos origin = connection.getServerPlayer().blockPosition();
                Villager villager = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
                villager.setNoAi(true);
                villager.setPersistenceRequired();
                villager.setVillagerData(villager.getVillagerData().withProfession(level.registryAccess(), VillagerProfession.FARMER).withLevel(1));
                villager.setPos(origin.getX() + 0.5, origin.getY(), origin.getZ() - 1.5);
                level.addFreshEntity(villager);
                return villager.getId();
            });
            connection.waitForChunksRender();
            context.waitFor(mc -> mc.level.getEntity(villagerId) != null);

            diagnostics.step("Interact with a villager", () -> {
                try (PacketRecording recording = diagnostics.startPacketRecording()) {
                    context.runOnClient(mc -> EntityAction.INTERACT.perform(mc.gameMode, mc.player, mc.level.getEntity(villagerId)));
                    context.waitFor(mc -> mc.gui.screen() instanceof MerchantScreen, 100);
                }
                boolean trading = world.getServer().computeOnServer(server ->
                        connection.getServerLevel().getEntity(villagerId) instanceof Villager villager
                                && villager.getTradingPlayer() == connection.getServerPlayer());
                if (!trading) {
                    throw new AssertionError("Server did not start trading with the player");
                }
                diagnostics.screenshot("merchant");
                context.runOnClient(mc -> mc.player.closeContainer());
            });
        }
    }
}