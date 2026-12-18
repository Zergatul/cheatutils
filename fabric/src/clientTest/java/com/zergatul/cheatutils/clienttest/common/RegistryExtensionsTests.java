package com.zergatul.cheatutils.clienttest.common;

import com.zergatul.cheatutils.clienttest.ClientTestEnvironment;
import com.zergatul.cheatutils.common.RegistryExtensions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class RegistryExtensionsTests {

    @BeforeAll
    public static void setup() {
        ClientTestEnvironment.minecraft();
    }

    @Test
    public void defaultBlockIsNotValid() {
        assertSame(Blocks.STONE, RegistryExtensions.safeParse(BuiltInRegistries.BLOCK, "minecraft:stone"));
        assertNull(RegistryExtensions.safeParse(BuiltInRegistries.BLOCK, "minecraft:air"));
        assertNull(RegistryExtensions.safeParse(BuiltInRegistries.BLOCK, "minecraft:unknown"));
        assertNull(RegistryExtensions.safeParse(BuiltInRegistries.BLOCK, "Invalid Id"));
    }

    /** Pig is the default entity type. */
    @Test
    public void defaultEntityTypeIsValid() {
        assertSame(EntityType.ZOMBIE, RegistryExtensions.safeParseEntityType("minecraft:zombie"));
        assertSame(EntityType.PIG, RegistryExtensions.safeParseEntityType("minecraft:pig"));
        assertNull(RegistryExtensions.safeParseEntityType("minecraft:unknown"));
        assertNull(RegistryExtensions.safeParseEntityType("Invalid Id"));
    }
}