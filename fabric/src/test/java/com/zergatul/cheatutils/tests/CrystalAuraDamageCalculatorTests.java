package com.zergatul.cheatutils.tests;

import com.zergatul.cheatutils.configs.modules.CrystalAuraConfig;
import com.zergatul.cheatutils.tests.utility.MockLevel;
import com.zergatul.cheatutils.tests.utility.MockPlayer;
import com.zergatul.cheatutils.utils.CrystalAuraDamageCalculator;
import com.zergatul.cheatutils.utils.FastCrystalAuraDamageCalculator;
import com.zergatul.cheatutils.utils.VanillaCrystalAuraDamageCalculator;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

public class CrystalAuraDamageCalculatorTests {

    @BeforeAll
    public static void init() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    public void zeroHitsTest1() {
        MockLevel level = MockLevel.create();
        level.platform(-64, -50, -50, 50, 50, Blocks.BEDROCK);
        level.block(20, -63, 20, Blocks.DIRT);

        MockPlayer player = new MockPlayer(level, "Tester");
        player.setPos(19.5, -63, 20.5);
        level.addFreshEntity(player);

        CrystalAuraConfig config = CrystalAuraConfig.defaults();

        CrystalAuraDamageCalculator calculator1 = new VanillaCrystalAuraDamageCalculator();
        CrystalAuraDamageCalculator calculator2 = new FastCrystalAuraDamageCalculator();
        calculator1.begin(level, config, player.getEyePosition(), 4);
        calculator2.begin(level, config, player.getEyePosition(), 4);
        float dmg1 = calculator1.calculateEndCrystalDamage(new Vec3(22.5, -63, 20.5), player);
        float dmg2 = calculator2.calculateEndCrystalDamage(new Vec3(22.5, -63, 20.5), player);

        Assertions.assertEquals(1.5f, dmg1);
        Assertions.assertEquals(1.5f, dmg2);
    }

    @Test
    public void fewHitsTest1() {
        MockLevel level = MockLevel.create();
        level.platform(-64, -50, -50, 50, 50, Blocks.BEDROCK);
        level.block(20, -63, 20, Blocks.DIRT);

        MockPlayer player = new MockPlayer(level, "Tester");
        player.setPos(19.5, -63, 20.5);
        level.addFreshEntity(player);

        CrystalAuraConfig config = CrystalAuraConfig.defaults();

        CrystalAuraDamageCalculator calculator1 = new VanillaCrystalAuraDamageCalculator();
        CrystalAuraDamageCalculator calculator2 = new FastCrystalAuraDamageCalculator();
        calculator1.begin(level, config, player.getEyePosition(), 4);
        calculator2.begin(level, config, player.getEyePosition(), 4);
        float dmg1 = calculator1.calculateEndCrystalDamage(new Vec3(23.5, -63, 20.5), player);
        float dmg2 = calculator2.calculateEndCrystalDamage(new Vec3(23.5, -63, 20.5), player);

        Assertions.assertEquals(4.4244447f, dmg1);
        Assertions.assertEquals(4.4244447f, dmg2);
    }

    @Test
    public void slabTest1() {
        MockLevel level = MockLevel.create();
        level.platform(-64, -50, -50, 50, 50, Blocks.BEDROCK);
        level.block(20, -63, 20, Blocks.STONE_SLAB.defaultBlockState());

        MockPlayer player = new MockPlayer(level, "Tester");
        player.setPos(19.5, -63, 20.5);
        level.addFreshEntity(player);

        CrystalAuraConfig config = CrystalAuraConfig.defaults();

        CrystalAuraDamageCalculator calculator1 = new VanillaCrystalAuraDamageCalculator();
        CrystalAuraDamageCalculator calculator2 = new FastCrystalAuraDamageCalculator();
        calculator1.begin(level, config, player.getEyePosition(), 4);
        calculator2.begin(level, config, player.getEyePosition(), 4);
        float dmg1 = calculator1.calculateEndCrystalDamage(new Vec3(21.5, -63, 20.5), player);
        float dmg2 = calculator2.calculateEndCrystalDamage(new Vec3(21.5, -63, 20.5), player);

        Assertions.assertEquals(1.5f, dmg1);
        Assertions.assertEquals(1.5f, dmg2);
    }

    @Test
    public void slabTest2() {
        MockLevel level = MockLevel.create();
        level.platform(-64, -50, -50, 50, 50, Blocks.BEDROCK);
        level.block(20, -63, 20, Blocks.STONE_SLAB.defaultBlockState());

        MockPlayer player = new MockPlayer(level, "Tester");
        player.setPos(19.5, -63, 20.5);
        level.addFreshEntity(player);

        CrystalAuraConfig config = CrystalAuraConfig.defaults();

        CrystalAuraDamageCalculator calculator1 = new VanillaCrystalAuraDamageCalculator();
        CrystalAuraDamageCalculator calculator2 = new FastCrystalAuraDamageCalculator();
        calculator1.begin(level, config, player.getEyePosition(), 4);
        calculator2.begin(level, config, player.getEyePosition(), 4);
        float dmg1 = calculator1.calculateEndCrystalDamage(new Vec3(22.5, -63, 20.5), player);
        float dmg2 = calculator2.calculateEndCrystalDamage(new Vec3(22.5, -63, 20.5), player);

        Assertions.assertEquals(26.070002f, dmg1);
        Assertions.assertEquals(26.070002f, dmg2);
    }

    @Test
    public void complexTest1() {
        MockLevel level = MockLevel.create();
        level.platform(-64, -50, -50, 50, 50, Blocks.BEDROCK);
        level.block(21, -63, 20, Blocks.OBSIDIAN);
        level.block(21, -62, 20, Blocks.BLACKSTONE_SLAB.defaultBlockState());
        level.block(22, -63, 19, Blocks.OBSIDIAN);

        MockPlayer player = new MockPlayer(level, "Tester");
        player.setPos(19.5, -63, 20.5);
        level.addFreshEntity(player);

        CrystalAuraConfig config = CrystalAuraConfig.defaults();

        CrystalAuraDamageCalculator calculator1 = new VanillaCrystalAuraDamageCalculator();
        CrystalAuraDamageCalculator calculator2 = new FastCrystalAuraDamageCalculator();
        calculator1.begin(level, config, player.getEyePosition(), 4);
        calculator2.begin(level, config, player.getEyePosition(), 4);
        float dmg1 = calculator1.calculateEndCrystalDamage(new Vec3(22.5, -62, 19.5), player);
        float dmg2 = calculator2.calculateEndCrystalDamage(new Vec3(22.5, -62, 19.5), player);

        Assertions.assertEquals(10.647066f, dmg1);
        Assertions.assertEquals(10.647066f, dmg2);
    }

    /** Same distance as {@link #zeroHitsTest1()}, dirt covers player from one crystal */
    @Test
    public void maxDamageIgnoresCover() {
        MockLevel level = MockLevel.create();
        level.platform(-64, -50, -50, 50, 50, Blocks.BEDROCK);
        level.block(20, -63, 20, Blocks.DIRT);

        MockPlayer player = new MockPlayer(level, "Tester");
        player.setPos(19.5, -63, 20.5);
        level.addFreshEntity(player);

        CrystalAuraConfig config = CrystalAuraConfig.defaults();
        Vec3 covered = new Vec3(22.5, -63, 20.5);
        Vec3 open = new Vec3(19.5, -63, 23.5);

        for (CrystalAuraDamageCalculator calculator : new CrystalAuraDamageCalculator[] { new VanillaCrystalAuraDamageCalculator(), new FastCrystalAuraDamageCalculator() }) {
            calculator.begin(level, config, player.getEyePosition(), 4);
            Assertions.assertEquals(1.5f, calculator.calculateEndCrystalDamage(covered, player));
            Assertions.assertEquals(84.1875f, calculator.calculateMaxEndCrystalDamage(covered, player));
            Assertions.assertEquals(84.1875f, calculator.calculateEndCrystalDamage(open, player));
            Assertions.assertEquals(84.1875f, calculator.calculateMaxEndCrystalDamage(open, player));
        }
    }
}