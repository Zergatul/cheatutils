package com.zergatul.cheatutils.modules.esp.block;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

public class BlockPositionsTests {

    @Test
    public void encodingsPreserveBoundaryIndicesAndAreDetachedFromBuilders() {
        BitSet bits = new BitSet();
        assertNull(SectionPositions.from(bits));
        for (int count : new int[] { 1, 5, 6, 255, 256, 4096 }) {
            bits.clear();
            bits.set(0, count - 1);
            bits.set(4095);
            SectionPositions section = SectionPositions.from(bits);
            assertNotNull(section);
            if (count <= 5) {
                assertInstanceOf(SectionPositions.Small.class, section);
            } else if (count < 256) {
                assertInstanceOf(SectionPositions.Sparse.class, section);
            } else {
                assertInstanceOf(SectionPositions.Dense.class, section);
            }

            BitSet expected = (BitSet) bits.clone();
            bits.clear();
            assertEquals(count, section.size());
            assertEquals(expected, section.mutableCopy());
            BitSet visited = new BitSet();
            section.visit(i -> {
                assertFalse(visited.get(i));
                visited.set(i);
                return true;
            });
            assertEquals(expected, visited);
            for (int i = 0; i < 4096; i++) {
                assertEquals(expected.get(i), section.contains(i));
            }
        }
    }

    @Test
    public void batchEditsRescansAndUnloadsPreserveOldSnapshots() {
        BlockPositions positions = BlockPositions.EMPTY;
        for (int z : new int[] { 0, 8, -4 }) {
            for (int x : new int[] { 3, -1, 2 }) {
                var editor = positions.new Editor(x, z, true);
                for (int i = 0; i < 4096; i++) {
                    editor.set(i & 15, -16 + (i >> 8), i >> 4 & 15, true);
                }
                editor.set(0, 80, 0, true);
                positions = editor.build();
            }
        }
        var editor = positions.new Editor(2, 0, false);
        for (int i = 5; i < 4096; i++) {
            editor.set(i & 15, -16 + (i >> 8), i >> 4 & 15, false);
        }
        var edited = editor.build();
        assertEquals(9 * 4097, positions.size());
        assertEquals(8 * 4097 + 6, edited.size());
        assertTrue(positions.contains(new BlockPos(47, -1, 15)));
        assertFalse(edited.contains(new BlockPos(47, -1, 15)));
        assertTrue(edited.contains(new BlockPos(32, 80, 0)));
        var emptyScan = edited.new Editor(2, 0, true).build();
        assertEquals(8 * 4097, emptyScan.size());
        for (int z : new int[] { 0, -4, 8 }) {
            for (int x : new int[] { 2, 3, -1 }) {
                emptyScan = emptyScan.withoutChunk(x, z);
            }
        }
        assertSame(BlockPositions.EMPTY, emptyScan);
    }

    @Test
    public void rangeMasksMatchBruteForce() {
        Random random = new Random(912);
        BlockPositions positions = BlockPositions.EMPTY;
        Set<BlockPos> all = new HashSet<>();
        for (int n = 0; n < 60; n++) {
            int cx = random.nextInt(-4, 5);
            int cz = random.nextInt(-4, 5);
            var editor = positions.new Editor(cx, cz, false);
            for (int i = 0; i < 500; i++) {
                int x = cx * 16 + random.nextInt(16);
                int y = random.nextInt(-64, 80);
                int z = cz * 16 + random.nextInt(16);
                editor.set(x, y, z, true);
                all.add(new BlockPos(x, y, z));
            }
            // Leaves an empty section between the random positions and this one.
            editor.set(cx * 16, 96, cz * 16, true);
            all.add(new BlockPos(cx * 16, 96, cz * 16));
            positions = editor.build();
        }
        assertEquals(all.size(), positions.size());
        for (int i = 0; i < 60; i++) {
            double x = i == 0 ? 0 : random.nextDouble(-64, 64);
            double y = i == 0 ? 0 : random.nextDouble(-100, 140);
            double z = i == 0 ? 0 : random.nextDouble(-64, 64);
            double outline = i % 2 == 0 ? 256 : 0;
            double tracer = i % 3 == 0 ? 1e18 : 64;
            double overlay = i % 5 == 0 ? 0 : 1024;
            Map<BlockPos, Integer> expected = new HashMap<>();
            for (BlockPos pos : all) {
                double dx = x - pos.getX(), dy = y - pos.getY(), dz = z - pos.getZ();
                double d = dx * dx + dy * dy + dz * dz;
                int mask = (d < outline ? 1 : 0) | (d < tracer ? 2 : 0) | (d < overlay ? 4 : 0);
                if (mask != 0) {
                    expected.put(pos, mask);
                }
            }
            positions.visit(new BlockRange(x, y, z, outline, tracer, overlay, (bx, by, bz, mask) -> {
                assertEquals(mask, expected.remove(new BlockPos(bx, by, bz)));
                return true;
            }));
            assertTrue(expected.isEmpty());
        }
        int[] calls = { 0 };
        positions.visit(new BlockRange(0, 0, 0, 1e18, 0, 0, (x, y, z, mask) -> {
            calls[0]++;
            return false;
        }));
        assertEquals(1, calls[0]);
    }
}