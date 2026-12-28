package com.zergatul.cheatutils.modules.esp.block;

import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.BitSet;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

// An immutable index for one block type. Only occupied rows and chunks are stored,
// sorted by world coordinates so queries never depend on the current view distance.
public final class BlockPositions {

    private static final Chunk[] NO_CHUNKS = new Chunk[0];
    static final BlockPositions EMPTY = new BlockPositions(new Row[0], 0);

    private final Row[] rows;
    private final int size;

    private BlockPositions(Row[] rows, int size) {
        this.rows = rows;
        this.size = size;
    }

    public int size() {
        return size;
    }

    public boolean contains(BlockPos pos) {
        Chunk chunk = findChunk(pos.getX() >> 4, pos.getZ() >> 4);
        SectionPositions section = chunk == null ? null : chunk.section(pos.getY() >> 4);
        return section != null && section.contains(index(pos.getX(), pos.getY(), pos.getZ()));
    }

    public void forEach(Consumer<BlockPos> action) {
        visit(new BlockRange(0, 0, 0, Double.POSITIVE_INFINITY, 0, 0, (x, y, z, _) -> {
            action.accept(new BlockPos(x, y, z));
            return true;
        }));
    }

    void visit(BlockRange range) {
        for (int i = lowerBound(rows, range.minZ); i < rows.length && rows[i].z <= range.maxZ; i++) {
            Row row = rows[i];
            Chunk[] chunks = row.chunks;
            for (int j = lowerBound(chunks, range.minX); j < chunks.length && chunks[j].x <= range.maxX; j++) {
                Chunk chunk = chunks[j];
                if (!range.intersectsChunk(chunk.x, row.z)) {
                    continue;
                }
                int first = Math.max(0, range.minY - chunk.minY);
                int last = Math.min(chunk.sections.length - 1, range.maxY - chunk.minY);
                for (int k = first; k <= last; k++) {
                    SectionPositions section = chunk.sections[k];
                    if (section != null && !range.visitSection(chunk.x, chunk.minY + k, row.z, section)) {
                        return;
                    }
                }
            }
        }
    }

    private static int index(int x, int y, int z) {
        return (y & 15) << 8 | (z & 15) << 4 | (x & 15);
    }

    private @Nullable Chunk findChunk(int x, int z) {
        int i = lowerBound(rows, z);
        if (i == rows.length || rows[i].z != z) {
            return null;
        }
        Chunk[] chunks = rows[i].chunks;
        int j = lowerBound(chunks, x);
        return j < chunks.length && chunks[j].x == x ? chunks[j] : null;
    }

    BlockPositions withoutChunk(int x, int z) {
        return withChunk(x, z, null);
    }

    private BlockPositions withChunk(int x, int z, @Nullable Chunk chunk) {
        int i = lowerBound(rows, z);
        boolean hasRow = i < rows.length && rows[i].z == z;
        Chunk[] chunks = hasRow ? rows[i].chunks : NO_CHUNKS;
        int j = lowerBound(chunks, x);
        Chunk old = j < chunks.length && chunks[j].x == x ? chunks[j] : null;
        if (old == chunk) {
            return this;
        }
        int count = size - (old == null ? 0 : old.count) + (chunk == null ? 0 : chunk.count);
        if (count == 0) {
            return EMPTY;
        }
        Chunk[] updated = replace(chunks, j, old != null, chunk);
        Row row = updated.length == 0 ? null : new Row(z, updated);
        return new BlockPositions(replace(rows, i, hasRow, row), count);
    }

    private interface Coordinate {
        int coordinate();
    }

    private record Row(int z, Chunk[] chunks) implements Coordinate {
        public int coordinate() {
            return z;
        }
    }

    private record Chunk(int x, int minY, SectionPositions[] sections, int count) implements Coordinate {
        public int coordinate() {
            return x;
        }

        @Nullable SectionPositions section(int y) {
            int i = y - minY;
            return i >= 0 && i < sections.length ? sections[i] : null;
        }
    }

    private static int lowerBound(Coordinate[] array, int key) {
        int lo = 0;
        int hi = array.length;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (array[mid].coordinate() < key) {
                lo = mid + 1;
            } else {
                hi = mid;
            }
        }
        return lo;
    }

    private static <T> T[] replace(T[] array, int index, boolean present, @Nullable T value) {
        int delta = value == null ? -1 : present ? 0 : 1;
        T[] copy = Arrays.copyOf(array, array.length + delta);
        if (delta != 0) {
            int src = present ? index + 1 : index;
            System.arraycopy(array, src, copy, src + delta, array.length - src);
        }
        if (value != null) {
            copy[index] = value;
        }
        return copy;
    }

    // A full scan replaces the chunk, even when the scan produces no matches.
    // Incremental updates copy only the touched sections, once per worker batch.
    final class Editor {
        private final int x;
        private final int z;
        private final @Nullable Chunk base;
        private final boolean rescan;
        private final Map<Integer, BitSet> changes = new HashMap<>();

        Editor(int x, int z, boolean rescan) {
            this.x = x;
            this.z = z;
            this.rescan = rescan;
            base = rescan ? null : findChunk(x, z);
        }

        void set(int x, int y, int z, boolean present) {
            int sy = y >> 4;
            int index = index(x, y, z);
            BitSet bits = changes.get(sy);
            if (bits == null) {
                SectionPositions section = base == null ? null : base.section(sy);
                if (present == (section != null && section.contains(index))) {
                    return;
                }
                bits = section == null ? new BitSet(4096) : section.mutableCopy();
                changes.put(sy, bits);
            }
            bits.set(index, present);
        }

        BlockPositions build() {
            if (changes.isEmpty()) {
                return rescan ? withoutChunk(x, z) : BlockPositions.this;
            }
            int min = base == null ? Integer.MAX_VALUE : base.minY;
            int max = base == null ? Integer.MIN_VALUE : base.minY + base.sections.length - 1;
            for (int y : changes.keySet()) {
                min = Math.min(min, y);
                max = Math.max(max, y);
            }
            SectionPositions[] sections = new SectionPositions[max - min + 1];
            if (base != null) {
                System.arraycopy(base.sections, 0, sections, base.minY - min, base.sections.length);
            }
            for (Map.Entry<Integer, BitSet> entry : changes.entrySet()) {
                sections[entry.getKey() - min] = SectionPositions.from(entry.getValue());
            }
            int count = 0;
            for (SectionPositions section : sections) {
                if (section != null) {
                    count += section.size();
                }
            }
            return withChunk(x, z, count == 0 ? null : new Chunk(x, min, sections, count));
        }
    }
}