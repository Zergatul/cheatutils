package com.zergatul.cheatutils.gametest.utility;

import com.zergatul.cheatutils.controllers.NetworkPacketsController;
import com.zergatul.cheatutils.gametest.api.context.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.mixins.ServerboundInteractPacketAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;

/** Observes the packet handlers after other modules have had a chance to cancel them. */
public final class PacketRecording implements AutoCloseable {

    // These handlers have no unsubscribe operation. Install one pair of handlers for the test JVM.
    // Handlers run on Netty threads. Construction and changes to active run on the Minecraft client thread.
    private static volatile PacketRecording active;

    static {
        NetworkPacketsController.instance.addClientPacketHandler(args -> record("C→S", args.packet));
        NetworkPacketsController.instance.addServerPacketHandler(args -> record("S→C", args.packet));
    }

    private final ClientGameTestContext context;
    private final PrintWriter writer;

    PacketRecording(ClientGameTestContext context, Path path, String test) {
        if (active != null) {
            throw new IllegalStateException("A packet recording is already active");
        }
        this.context = context;
        try {
            writer = new PrintWriter(Files.newBufferedWriter(path, StandardOpenOption.CREATE, StandardOpenOption.APPEND), true);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        writer.println("--- " + test + " started " + Instant.now() + " ---");
        active = this;
    }

    @Override
    public void close() {
        context.runOnClient(mc -> {
            synchronized (PacketRecording.class) {
                if (active == this) {
                    active = null;
                    writer.println("--- stopped " + Instant.now() + " ---");
                    writer.close();
                    // Report I/O failures to the test without interrupting packet handling.
                    if (writer.checkError()) {
                        throw new IllegalStateException("Failed to write packets.log");
                    }
                }
            }
        });
    }

    private static synchronized boolean record(String direction, Packet<?> packet) {
        if (active != null) {
            var player = Minecraft.getInstance().player;
            String prefix = "Tick " + (player == null ? "-" : player.tickCount) + " " + direction + " ";
            active.writer.println(prefix + describe(packet));
            // Vanilla handles the contents directly, without another packet event.
            if (packet instanceof ClientboundBundlePacket bundle) {
                for (Packet<?> child : bundle.subPackets()) {
                    active.writer.println(prefix + "  " + describe(child));
                }
            }
        }
        return true;
    }

    private static String describe(Packet<?> packet) {
        Class<?> type = packet.getClass();
        String name = type.getName().substring(type.getPackageName().length() + 1).replace('$', '.');
        return name + switch (packet) {
            case ServerboundSetCarriedItemPacket p -> " slot=" + p.getSlot();
            case ServerboundPlayerActionPacket p -> " " + p.getAction() + " pos=" + p.getPos().toShortString()
                    + " face=" + p.getDirection() + " sequence=" + p.getSequence();
            case ServerboundUseItemOnPacket p -> " hand=" + p.getHand() + " pos=" + p.getHitResult().getBlockPos().toShortString()
                    + " face=" + p.getHitResult().getDirection() + " sequence=" + p.getSequence();
            case ServerboundUseItemPacket p -> " hand=" + p.getHand() + " sequence=" + p.getSequence();
            case ServerboundInteractPacket p -> " entity=" + ((ServerboundInteractPacketAccessor) p).getEntityId_Test() + interaction(p);
            case ServerboundMovePlayerPacket p ->
                    (p.hasPosition() ? " pos=" + p.getX(0) + "," + p.getY(0) + "," + p.getZ(0) : "")
                    + (p.hasRotation() ? " yaw=" + p.getYRot(0) + " pitch=" + p.getXRot(0) : "")
                    + " onGround=" + p.isOnGround();
            case ServerboundPlayerCommandPacket p -> " " + p.getAction() + " entity=" + p.getId();
            case ServerboundContainerClickPacket p -> " container=" + p.getContainerId() + " slot=" + p.getSlotNum()
                    + " button=" + p.getButtonNum() + " action=" + p.getClickType();
            case ClientboundSetCarriedItemPacket p -> " slot=" + p.getSlot();
            case ClientboundContainerSetSlotPacket p -> " container=" + p.getContainerId() + " slot=" + p.getSlot()
                    + " item=" + item(p.getItem());
            case ClientboundBlockChangedAckPacket p -> " sequence=" + p.sequence();
            case ClientboundBlockUpdatePacket p -> " pos=" + p.getPos().toShortString()
                    + " block=" + BuiltInRegistries.BLOCK.getKey(p.getBlockState().getBlock());
            case ClientboundUpdateAttributesPacket p -> " entity=" + p.getEntityId() + " count=" + p.getValues().size();
            case ClientboundPlayerPositionPacket p -> " id=" + p.getId() + " pos=" + new Vec3(p.getX(), p.getY(), p.getZ())
                    + " relative=" + p.getRelativeArguments();
            case ClientboundRespawnPacket p -> " dimension=" + p.commonPlayerSpawnInfo().dimension().location();
            default -> "";
        };
    }

    // 1.21.11 sends attacks and interactions in one packet
    private static String interaction(ServerboundInteractPacket packet) {
        StringBuilder builder = new StringBuilder();
        packet.dispatch(new ServerboundInteractPacket.Handler() {
            @Override
            public void onInteraction(InteractionHand hand) {
                builder.append(" INTERACT hand=").append(hand);
            }

            @Override
            public void onInteraction(InteractionHand hand, Vec3 location) {
                builder.append(" INTERACT_AT hand=").append(hand).append(" location=").append(location);
            }

            @Override
            public void onAttack() {
                builder.append(" ATTACK");
            }
        });
        return builder.toString();
    }

    private static String item(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()) + " x" + stack.getCount();
    }
}