package com.zergatul.cheatutils.clienttest.common;

import com.zergatul.cheatutils.clienttest.ClientTestEnvironment;
import com.zergatul.cheatutils.common.RegistryExtensions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityTypes;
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
        assertSame(Blocks.STONE, RegistryExtensions.safeParseNoDefault(BuiltInRegistries.BLOCK, "minecraft:stone"));
        assertNull(RegistryExtensions.safeParseNoDefault(BuiltInRegistries.BLOCK, "minecraft:air"));
        assertNull(RegistryExtensions.safeParseNoDefault(BuiltInRegistries.BLOCK, "minecraft:unknown"));
        assertNull(RegistryExtensions.safeParseNoDefault(BuiltInRegistries.BLOCK, "Invalid Id"));
    }

    /** Pig is the default entity type. */
    @Test
    public void defaultEntityTypeIsValid() {
        assertSame(EntityTypes.ZOMBIE, RegistryExtensions.safeParse(BuiltInRegistries.ENTITY_TYPE, "minecraft:zombie"));
        assertSame(EntityTypes.PIG, RegistryExtensions.safeParse(BuiltInRegistries.ENTITY_TYPE, "minecraft:pig"));
        assertNull(RegistryExtensions.safeParse(BuiltInRegistries.ENTITY_TYPE, "minecraft:unknown"));
        assertNull(RegistryExtensions.safeParse(BuiltInRegistries.ENTITY_TYPE, "Invalid Id"));
    }
}