package com.zergatul.cheatutils.clienttest;

import com.zergatul.cheatutils.mixins.common.accessors.MultiPlayerGameModeAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class ClientWorldTests {

    @BeforeAll
    public static void init() {
        ClientTestEnvironment.minecraft();
    }

    @Test
    public void worldBecomesCurrentClientWorld() {
        ClientWorld world = ClientWorld.create(2);
        Minecraft mc = Minecraft.getInstance();
        assertSame(world.level(), mc.level);
        assertSame(world.player(), mc.player);
        assertSame(world.gameMode(), mc.gameMode);
        assertSame(world.listener(), mc.getConnection());
        assertSame(world.level(), world.listener().getLevel());
        assertTrue(world.level().entitiesForRendering().iterator().hasNext());
    }

    @Test
    public void localPlayerIsInSurvival() {
        ClientWorld world = ClientWorld.create(1);
        assertEquals(GameType.SURVIVAL, world.player().gameMode());
        assertEquals(GameType.SURVIVAL, world.gameMode().getPlayerMode());
        assertFalse(world.player().isCreative());
        assertFalse(world.player().getAbilities().instabuild);
        assertEquals(new BlockPos(0, ClientWorld.DEFAULT_Y, 0), world.player().blockPosition());
    }

    @Test
    public void blocksAreStoredInVanillaChunks() {
        ClientWorld world = ClientWorld.create(1);
        world.setBlock(3, 64, -5, Blocks.OBSIDIAN);
        world.fill(-16, 63, -16, 31, 63, 31, Blocks.BEDROCK);

        assertEquals(Blocks.OBSIDIAN, world.level().getBlockState(new BlockPos(3, 64, -5)).getBlock());
        assertEquals(Blocks.BEDROCK, world.level().getBlockState(new BlockPos(31, 63, -16)).getBlock());
        assertTrue(world.level().getBlockState(new BlockPos(3, 65, -5)).isAir());
        assertInstanceOf(LevelChunk.class, world.level().getChunkSource().getChunk(0, -1, false));
        assertTrue(world.level().getChunkSource().hasChunk(1, 1));
        assertFalse(world.level().getChunkSource().hasChunk(2, 0));
        assertThrows(IllegalArgumentException.class, () -> world.setBlock(32, 64, 0, Blocks.STONE));
        // heightmaps are updated
        assertEquals(64, world.level().getChunkAt(new BlockPos(3, 0, -5)).getHeight(Heightmap.Types.MOTION_BLOCKING, 3, -5));
    }

    @Test
    public void entitiesAreVisibleToLevelQueries() {
        ClientWorld world = ClientWorld.create(1);
        world.fill(-2, 63, -2, 2, 63, 2, Blocks.OBSIDIAN);
        RemotePlayer target = world.addPlayer("Target", 2.5, 64, 0.5);
        EndCrystal crystal = world.addEndCrystal(0, 63, 2);

        List<Object> all = new ArrayList<>();
        world.level().entitiesForRendering().forEach(all::add);
        assertTrue(all.contains(target));
        assertTrue(all.contains(crystal));
        assertEquals(List.of(crystal), world.level().getEntities(EntityTypes.END_CRYSTAL, new AABB(-3, 60, -3, 3, 70, 3), _ -> true));
        assertSame(crystal, world.level().getEntity(crystal.getId()));
        assertEquals(GameType.SURVIVAL, target.gameMode());
    }

    @Test
    public void attackIsSentThroughConnection() {
        ClientWorld world = ClientWorld.create(1);
        world.fill(-2, 63, -2, 2, 63, 2, Blocks.OBSIDIAN);
        EndCrystal crystal = world.addEndCrystal(0, 63, 2);
        world.clearSentPackets();

        world.gameMode().attack(world.player(), crystal);

        List<Packet<?>> packets = world.takeSentPackets();
        ServerboundAttackPacket attack = packets.stream()
                .filter(ServerboundAttackPacket.class::isInstance)
                .map(ServerboundAttackPacket.class::cast)
                .findFirst()
                .orElseThrow(() -> new AssertionError("No attack packet in " + packets));
        assertEquals(crystal.getId(), attack.entityId());
        assertTrue(world.takeSentPackets().isEmpty());
    }

    @Test
    public void vanillaDataHasTagsAndComponents() {
        ClientWorld world = ClientWorld.create(0);
        // datapack registry tags
        assertTrue(world.level().damageSources().explosion(null).is(DamageTypeTags.IS_EXPLOSION));
        // built-in registry tags
        assertTrue(Blocks.OBSIDIAN.defaultBlockState().is(BlockTags.DRAGON_IMMUNE));
        assertTrue(world.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(Enchantments.BLAST_PROTECTION).isPresent());
        // default item components
        RemotePlayer target = world.addPlayer("Target", 3, 64, 3);
        world.equip(target, EquipmentSlot.CHEST, new ItemStack(Items.NETHERITE_CHESTPLATE));
        assertEquals(8, target.getArmorValue());
        assertEquals(3, target.getAttributeValue(Attributes.ARMOR_TOUGHNESS));
        world.equip(target, EquipmentSlot.CHEST, ItemStack.EMPTY);
        assertEquals(0, target.getArmorValue());
    }

    @Test
    public void modMixinsApplyToClientObjects() {
        ClientWorld world = ClientWorld.create(0);
        assertFalse(((MultiPlayerGameModeAccessor) world.gameMode()).getIsDestroying_CU());
        // MixinLocalPlayer override, reach config is not enabled by default
        assertEquals(4.5, world.player().blockInteractionRange());
    }
}