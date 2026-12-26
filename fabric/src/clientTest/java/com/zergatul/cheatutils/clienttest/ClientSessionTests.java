package com.zergatul.cheatutils.clienttest;

import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.concurrent.LevelUnloadedException;
import com.zergatul.cheatutils.controllers.FakeRotation;
import com.zergatul.cheatutils.scripting.modules.DelayApi;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.AutoClose;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

import static org.junit.jupiter.api.Assertions.*;

public class ClientSessionTests {

    private static int dimensionChanges;
    private static int blockUpdatePackets;

    @AutoClose
    private final ClientSession session = new ClientSession();

    @BeforeAll
    public static void init() {
        ClientTestEnvironment.minecraft();
        Events.DimensionChange.add(() -> dimensionChanges++);
        Events.BeforeHandlePacketClientThread.add((listener, packet) -> {
            if (packet instanceof ClientboundBlockUpdatePacket) {
                blockUpdatePackets++;
            }
            return true;
        });
    }

    @Test
    public void rejoiningAfterDimensionChangeDoesNotFireAnotherDimensionChange() {
        int before = dimensionChanges;
        ClientWorld overworld = session.join(0);
        assertEquals(before, dimensionChanges, "initial join");

        ClientWorld nether = session.changeDimension(Level.NETHER);
        assertEquals(before + 1, dimensionChanges, "travel to the Nether");
        assertSame(Level.NETHER, nether.level().dimension());
        assertSame(overworld.listener(), nether.listener());
        assertNotSame(overworld.player(), nether.player());

        session.disconnect();
        assertEquals(before + 1, dimensionChanges, "disconnect");
        Minecraft mc = Minecraft.getInstance();
        assertNull(mc.level);
        assertNull(mc.player);
        assertNull(mc.gameMode);
        assertFalse(nether.listener().getConnection().isConnected());

        ClientWorld rejoined = session.join(0);
        assertNotSame(nether.listener(), rejoined.listener());
        assertSame(Level.OVERWORLD, mc.level.dimension());
        assertEquals(before + 1, dimensionChanges, "fresh login after disconnect");
    }

    @Test
    public void respawnReplacesOnlyThePlayerAndKeepsLevelDelays() {
        int before = dimensionChanges;
        ClientWorld world = session.join(0);
        LocalPlayer original = world.player();
        CompletableFuture<Void> delay = new DelayApi().ticks(1);

        LocalPlayer replacement = session.respawn();
        assertNotSame(original, replacement);
        assertSame(replacement, world.player());
        assertSame(replacement, Minecraft.getInstance().player);
        assertSame(replacement, world.level().getEntity(original.getId()));
        assertSame(world.listener(), replacement.connection);
        assertEquals(before, dimensionChanges);
        assertFalse(delay.isDone());
        session.tick(1);
        assertTrue(delay.isDone() && !delay.isCompletedExceptionally());
    }

    @Test
    public void onlyClientDelaysContinueInTheMenu() {
        DelayApi delay = new DelayApi();
        FakeRotation rotation = FakeRotation.INSTANCE;
        session.join(0);
        CompletableFuture<Void> inGame = delay.ticks(3);
        CompletableFuture<Void> client = delay.clientTicks(3);
        session.tick(1);
        assertNotNull(rotation.getLastSentRotation());

        session.disconnect();
        assertInstanceOf(LevelUnloadedException.class, assertThrows(ExecutionException.class, inGame::get).getCause());
        session.tick(1);
        assertFalse(client.isDone());
        session.tick(1);
        assertTrue(client.isDone() && !client.isCompletedExceptionally());
        assertNull(rotation.getLastSentRotation());

        session.join(0);
        CompletableFuture<Void> next = delay.ticks(1);
        session.tick(1);
        assertTrue(next.isDone() && !next.isCompletedExceptionally());
        assertNotNull(rotation.getLastSentRotation());
    }

    @Test
    public void receivedPacketGoesThroughModEventAndVanillaHandler() {
        ClientWorld world = session.join(0);
        BlockPos pos = new BlockPos(1, 64, 1);
        Packet<? super ClientPacketListener> packet = new ClientboundBlockUpdatePacket(pos, Blocks.STONE.defaultBlockState());
        int before = blockUpdatePackets;

        session.receive(packet);
        assertEquals(before + 1, blockUpdatePackets);
        assertSame(Blocks.STONE, world.level().getBlockState(pos).getBlock());
    }
}