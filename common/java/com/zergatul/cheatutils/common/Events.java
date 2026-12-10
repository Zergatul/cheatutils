package com.zergatul.cheatutils.common;

import com.zergatul.cheatutils.common.events.*;
import com.zergatul.cheatutils.modules.PanicModeCategory;
import com.zergatul.cheatutils.controllers.SnapshotChunk;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.joml.Vector2ic;

import java.util.function.Consumer;

/**
 * Adding event handler accepts priority. Handlers run in ascending priority order.
 */
public class Events {
    // to better understand sequence of events they are ordered in trigger order

    // client thread, outside the config store lock: after a profile was published (including the initial one at the first client tick)
    public static final SimpleEventHandler ProfileLoaded = new SimpleEventHandler(true);

    // Minecraft.runTick() : begin
    public static final SimpleEventHandler BeforeProcessQueuedPackets = new SimpleEventHandler(PanicModeCategory.AUTOMATION);
    // PacketProcessor.processQueuedPackets() : begin

    // not all packets are handled from client thread
    // some non-essential system packets are handled from Netty thread
    // examples:
    // - login handshake packets
    // - ClientboundKeepAlivePacket
    // - ClientboundChunkBatchFinishedPacket
    public static final S2CPacketEventHandler BeforeHandlePacketClientThread = new S2CPacketEventHandler(PanicModeCategory.AUTOMATION);

    public static final ParameterizedEventHandler<Entity> EntityAdded = new ParameterizedEventHandler<>(PanicModeCategory.WORLD);
    public static final ParameterizedEventHandler<Entity> EntityRemoved = new ParameterizedEventHandler<>(PanicModeCategory.WORLD);
    // PacketProcessor.processQueuedPackets() : end
    public static final SimpleEventHandler AfterProcessQueuedPackets = new SimpleEventHandler(PanicModeCategory.GENERAL);

    public static final SimpleEventHandler ClientTickStart = new SimpleEventHandler(PanicModeCategory.GENERAL);
    public static final SimpleEventHandler InGameTickStart = new SimpleEventHandler(PanicModeCategory.GENERAL);
    // GameRenderer.pick(1)
    public static final SimpleEventHandler RenderStateExtractStart = new SimpleEventHandler(PanicModeCategory.VISUALS);
    public static final ParameterizedEventHandler<DeltaTracker> RenderTickStart = new ParameterizedEventHandler<>(PanicModeCategory.VISUALS);
    // GameRenderer.pick(partial)
    public static final CancelableEventHandler<SimpleCancellableEvent> ModifyFieldOfViewAnimation = new CancelableEventHandler<>(PanicModeCategory.VISUALS);
    public static final CancelableEventHandler<SimpleCancellableEvent> ModifyFieldOfViewBasedOnLiquid = new CancelableEventHandler<>(PanicModeCategory.VISUALS);
    public static final ParameterizedEventHandler<ModifyFieldOfViewEvent> ModifyCalculatedFieldOfView = new ParameterizedEventHandler<>(PanicModeCategory.VISUALS);
    public static final SimpleEventHandler BeforeRenderWorld = new SimpleEventHandler(PanicModeCategory.VISUALS);
    public static final ParameterizedEventHandler<RenderWorldLastEvent> AfterRenderWorld = new ParameterizedEventHandler<>(PanicModeCategory.VISUALS);
    // GetFieldOfView again
    public static final ParameterizedEventHandler<RenderGuiEvent> PreRenderGui = new ParameterizedEventHandler<>(PanicModeCategory.VISUALS);
    public static final ParameterizedEventHandler<RenderGuiEvent> PostRenderGui = new ParameterizedEventHandler<>(PanicModeCategory.VISUALS);

    public static final SimpleEventHandler BeforeHandleKeyBindings = new SimpleEventHandler(PanicModeCategory.AUTOMATION);
    public static final ParameterizedEventHandler<BlockPos> StartDestroyBlock = new ParameterizedEventHandler<>(PanicModeCategory.AUTOMATION);
    public static final ParameterizedEventHandler<ContinueDestroyBlockEvent> ContinueDestroyBlock = new ParameterizedEventHandler<>(PanicModeCategory.AUTOMATION);
    public static final SimpleEventHandler AfterHandleKeyBindings = new SimpleEventHandler(PanicModeCategory.AUTOMATION);

    public static final SimpleEventHandler BeforeEntitiesTick = new SimpleEventHandler(PanicModeCategory.AUTOMATION);

    public static final SimpleEventHandler BeforePlayerAiStep = new SimpleEventHandler(PanicModeCategory.MOVEMENT);
    public static final SimpleEventHandler ModifyPlayerInput = new SimpleEventHandler(PanicModeCategory.MOVEMENT);
    // player position is calculated here
    public static final SimpleEventHandler AfterPlayerAiStep = new SimpleEventHandler(PanicModeCategory.MOVEMENT);

    public static final SimpleEventHandler BeforeSendPlayerPos = new SimpleEventHandler(PanicModeCategory.MOVEMENT);
    // send player position to the server
    public static final SimpleEventHandler AfterSendPlayerPos = new SimpleEventHandler(PanicModeCategory.MOVEMENT);

    public static final SimpleEventHandler ClientTickEnd = new SimpleEventHandler(PanicModeCategory.GENERAL);
    public static final SimpleEventHandler InGameTickEnd = new SimpleEventHandler(PanicModeCategory.GENERAL);

    public static final SimpleEventHandler RenderBuffersCleanUp = new SimpleEventHandler(true);

    // can be triggered from almost any place
    // this event runs only from main thread
    // although some events are getting sent from Netty thread, they are mostly system-level events
    // and are not particularly interesting by most modules
    // examples:
    // - login handshake packets
    // - ServerboundKeepAlivePacket
    // - ServerboundChunkBatchReceivedPacket
    public static final C2SPacketEventHandler BeforeSendPacketClientThread = new C2SPacketEventHandler(PanicModeCategory.AUTOMATION);

    // processes all packets in Netty thread
    // runs after BeforeSendPacketClientThread
    //public static final LitePacketEventHandler BeforeSendPacketNettyThread = new LitePacketEventHandler();

    // runs after each frame rendered, close to the main game loop
    public static final SimpleEventHandler InternalMainLoopFrameEnd = new SimpleEventHandler(true);
    public static final SimpleEventHandler MainLoopFrameEnd = new SimpleEventHandler(PanicModeCategory.GENERAL);


    public static final SimpleEventHandler OnBeforePick = new SimpleEventHandler(PanicModeCategory.GENERAL);
    public static final SimpleEventHandler OnAfterPick = new SimpleEventHandler(PanicModeCategory.GENERAL);


    public static final ParameterizedEventHandler<Connection> ClientPlayerLoggingIn = new ParameterizedEventHandler<>(true);
    public static final SimpleEventHandler ClientPlayerLoggingOut = new SimpleEventHandler(true);
    public static final ParameterizedEventHandler<LevelChunk> RawChunkLoaded = new ParameterizedEventHandler<>(PanicModeCategory.WORLD);
    public static final ParameterizedEventHandler<LevelChunk> RawChunkUnloaded = new ParameterizedEventHandler<>(PanicModeCategory.WORLD);
    public static final ParameterizedEventHandler<BlockUpdateEvent> RawBlockUpdated = new ParameterizedEventHandler<>(PanicModeCategory.WORLD);

    // below 3 events run in separate thread owned by BlockEventsProcessor class
    public static final ParameterizedEventHandler<SnapshotChunk> ChunkLoaded = new ParameterizedEventHandler<>(true);
    public static final ParameterizedEventHandler<ChunkPos> ChunkUnloaded = new ParameterizedEventHandler<>(true);
    public static final ParameterizedEventHandler<BlockUpdateEvent> BlockUpdated = new ParameterizedEventHandler<>(true);


    public static final CancelableEventHandler<PreRenderGuiOverlayEvent> PreRenderGuiOverlay = new CancelableEventHandler<>(PanicModeCategory.VISUALS);

    public static final CancelableEventHandler<MouseScrollEvent> MouseScroll = new CancelableEventHandler<>(PanicModeCategory.INTERFACE);

    public static final SimpleEventHandler LevelUnload = new SimpleEventHandler(true);
    public static final SimpleEventHandler DimensionChange = new SimpleEventHandler(true);
    public static final ParameterizedEventHandler<GatherTooltipComponentsEvent> GatherTooltipComponents = new ParameterizedEventHandler<>(PanicModeCategory.INTERFACE);

    public static final CancelableEventHandler<PreRenderTooltipEvent> PreRenderTooltip = new CancelableEventHandler<>(PanicModeCategory.VISUALS);
    public static final ParameterizedEventHandler<Vector2ic> TooltipPositioned = new ParameterizedEventHandler<>(PanicModeCategory.VISUALS);
    public static final SimpleEventHandler PostRenderTooltip = new SimpleEventHandler(PanicModeCategory.VISUALS);
    public static final ParameterizedEventHandler<ScreenRenderEvent> AfterScreenRendered = new ParameterizedEventHandler<>(PanicModeCategory.VISUALS);
    public static final CancelableEventHandler<SendChatEvent> SendChat = new CancelableEventHandler<>(PanicModeCategory.INTERFACE);

    public static final ParameterizedEventHandler<Entity> EntityInteract = new ParameterizedEventHandler<>(PanicModeCategory.AUTOMATION);
    public static final ParameterizedEventHandler<BlockPos> BeforeInstaMine = new ParameterizedEventHandler<>(PanicModeCategory.AUTOMATION);
    public static final SimpleEventHandler WindowResize = new SimpleEventHandler(true);
    public static final ParameterizedEventHandler<Component> ChatMessageAdded = new ParameterizedEventHandler<>(PanicModeCategory.INTERFACE);
    public static final SimpleEventHandler Close = new SimpleEventHandler(true);
    public static final ParameterizedEventHandler<ContainerClickEvent> ContainerMenuClick = new ParameterizedEventHandler<>(PanicModeCategory.INTERFACE);
    public static final CancelableEventHandler<ContainerScreenCalculateHoveredSlotEvent> ContainerCalculateHoveredSlot = new CancelableEventHandler<>(PanicModeCategory.INTERFACE);
    public static final CancelableEventHandler<PlayerReleaseUsingItemEvent> PlayerReleaseUsingItem = new CancelableEventHandler<>(PanicModeCategory.COMBAT);
    public static final CancelableEventHandler<PlayerTurnByMouseEvent> PlayerTurnByMouse = new CancelableEventHandler<>(PanicModeCategory.MOVEMENT);
    public static final ParameterizedEventHandler<PlayerInfoUpdateEvent> PlayerInfoUpdated = new ParameterizedEventHandler<>(PanicModeCategory.INTERFACE);
    public static final ParameterizedEventHandler<ContainerScreenRenderEvent> ContainerScreenAfterRenderContents = new ParameterizedEventHandler<>(PanicModeCategory.VISUALS);
    public static final ParameterizedEventHandler<ResizeEvent> FramebuffersResize = new ParameterizedEventHandler<>(true);

    //Attack Events ======================
    public static final CancelableEventHandler<BeforeAttackEvent> BeforeAttack = new CancelableEventHandler<>(PanicModeCategory.COMBAT);
    public static final SimpleEventHandler AfterAttack = new SimpleEventHandler(PanicModeCategory.COMBAT);
    public static final SimpleEventHandler BeforeStartAttack = new SimpleEventHandler(PanicModeCategory.COMBAT);
    public static final SimpleEventHandler AfterStartAttack = new SimpleEventHandler(PanicModeCategory.COMBAT);
    //=====================================

    static {
        ClientTickStart.add(() -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null && mc.player != null) {
                InGameTickStart.trigger();
            }
        });
        ClientTickEnd.add(() -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null && mc.player != null) {
                InGameTickEnd.trigger();
            }
        });
    }

    /**
     * binds 2 functions to the beforeAttack and afterAttack event respectively.
     * Tries to ensure that the order of module execution is preserved <br>
     * Example: <br>
     * if there are 2 actions bound:
     * <p>
     * breachSwap and criticals, it should function like this:
     * <p>
     * {@code BreachSwapBefore -> CriticalsBefore -> Vanilla code -> CriticalsAfter -> BreachSwapAfter} <br>
     * This ensures that the cleanup for each module always gets the same state as its initial condition
     */

    public static void AttackEventHandler(Consumer<BeforeAttackEvent> beforeAttackFunction, Runnable afterAttackFunction, int priority) {
        BeforeAttack.add(beforeAttackFunction, priority);
        AfterAttack.add(afterAttackFunction, -priority);
    }
}