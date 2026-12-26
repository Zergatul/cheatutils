package com.zergatul.cheatutils.gametest.utility;

import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.gametest.framework.ClientGameTestContext;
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

/** Observes the client-thread packet events after other modules have had a chance to cancel them. */
public final class PacketRecording implements AutoCloseable {

    // These events have no unsubscribe operation. Install one pair of listeners for the test JVM.
    // Construction, event callbacks and changes to active all run on the Minecraft client thread.
    private static PacketRecording active;

    static {
        Events.BeforeSendPacketClientThread.add((connection, packet) -> record("C→S", packet), Integer.MAX_VALUE);
        Events.BeforeHandlePacketClientThread.add((listener, packet) -> record("S→C", packet), Integer.MAX_VALUE);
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
            if (active == this) {
                active = null;
                writer.println("--- stopped " + Instant.now() + " ---");
                writer.close();
                // Report I/O failures to the test without interrupting packet handling.
                if (writer.checkError()) {
                    throw new IllegalStateException("Failed to write packets.log");
                }
            }
        });
    }

    private static boolean record(String direction, Packet<?> packet) {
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
        return name + describeContents(packet);
    }

    private static String describeContents(Packet<?> packet) {
        if (packet instanceof ServerboundSetCarriedItemPacket p) {
            return " slot=" + p.getSlot();
        }
        if (packet instanceof ServerboundPlayerActionPacket p) {
            return " " + p.getAction() + " pos=" + p.getPos().toShortString()
                    + " face=" + p.getDirection() + " sequence=" + p.getSequence();
        }
        if (packet instanceof ServerboundUseItemOnPacket p) {
            return " hand=" + p.getHand() + " pos=" + p.getHitResult().getBlockPos().toShortString()
                    + " face=" + p.getHitResult().getDirection() + " sequence=" + p.getSequence();
        }
        if (packet instanceof ServerboundUseItemPacket p) {
            return " hand=" + p.getHand() + " sequence=" + p.getSequence();
        }
        if (packet instanceof ServerboundInteractPacket p) {
            return " entity=" + ((ServerboundInteractPacketAccessor) p).getEntityId_Test() + interaction(p);
        }
        if (packet instanceof ServerboundMovePlayerPacket p) {
            return (p.hasPosition() ? " pos=" + p.getX(0) + "," + p.getY(0) + "," + p.getZ(0) : "")
                    + (p.hasRotation() ? " yaw=" + p.getYRot(0) + " pitch=" + p.getXRot(0) : "")
                    + " onGround=" + p.isOnGround();
        }
        if (packet instanceof ServerboundPlayerCommandPacket p) {
            return " " + p.getAction() + " entity=" + p.getId();
        }
        if (packet instanceof ServerboundContainerClickPacket p) {
            return " container=" + p.getContainerId() + " slot=" + p.getSlotNum()
                    + " button=" + p.getButtonNum() + " action=" + p.getClickType();
        }
        if (packet instanceof ClientboundSetCarriedItemPacket p) {
            return " slot=" + p.getSlot();
        }
        if (packet instanceof ClientboundContainerSetSlotPacket p) {
            return " container=" + p.getContainerId() + " slot=" + p.getSlot()
                    + " item=" + item(p.getItem());
        }
        if (packet instanceof ClientboundBlockChangedAckPacket p) {
            return " sequence=" + p.sequence();
        }
        if (packet instanceof ClientboundBlockUpdatePacket p) {
            return " pos=" + p.getPos().toShortString()
                    + " block=" + BuiltInRegistries.BLOCK.getKey(p.getBlockState().getBlock());
        }
        if (packet instanceof ClientboundUpdateAttributesPacket p) {
            return " entity=" + p.getEntityId() + " count=" + p.getValues().size();
        }
        if (packet instanceof ClientboundPlayerPositionPacket p) {
            return " id=" + p.getId() + " pos=" + new Vec3(p.getX(), p.getY(), p.getZ())
                    + " relative=" + p.getRelativeArguments();
        }
        if (packet instanceof ClientboundRespawnPacket p) {
            return " dimension=" + p.getDimension().location();
        }
        return "";
    }

    // attacks and interactions are sent in one packet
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