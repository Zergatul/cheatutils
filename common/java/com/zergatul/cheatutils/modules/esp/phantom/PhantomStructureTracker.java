package com.zergatul.cheatutils.modules.esp.phantom;

import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Structures that intersect at least one loaded chunk. Used only from the phantom server thread.
 */
@NullMarked
class PhantomStructureTracker {

    private final Map<Key, Entry> entries = new HashMap<>();
    private List<PhantomStructure> snapshot = List.of();
    private boolean changed;

    public void onChunkLoaded(ServerLevel level, ChunkAccess chunk) {
        for (Map.Entry<Structure, LongSet> reference : chunk.getAllReferences().entrySet()) {
            Structure structure = reference.getKey();
            for (LongIterator iterator = reference.getValue().iterator(); iterator.hasNext(); ) {
                long startPos = iterator.nextLong();
                // already generated: it is a dependency of the loaded chunk
                ChunkAccess startChunk = level.getChunkSource().getChunk(
                        ChunkPos.getX(startPos), ChunkPos.getZ(startPos), ChunkStatus.STRUCTURE_STARTS, true);
                StructureStart start = startChunk == null ? null : startChunk.getStartForStructure(structure);
                if (start == null || start.getPieces().isEmpty()) {
                    continue;
                }

                Entry entry = entries.computeIfAbsent(new Key(structure, startPos), _ -> new Entry());
                entry.chunks.add(chunk.getPos().pack());

                // some structures adjust their height when the first chunk is generated, so boundaries are not final
                PhantomStructure current = create(level, start);
                if (!current.equals(entry.structure)) {
                    entry.structure = current;
                    changed = true;
                }
            }
        }
    }

    public void onChunkReleased(ChunkPos pos) {
        long key = pos.pack();
        changed |= entries.values().removeIf(entry -> entry.chunks.remove(key) && entry.chunks.isEmpty());
    }

    public List<PhantomStructure> getSnapshot() {
        if (changed) {
            changed = false;
            snapshot = entries.values().stream().map(entry -> Objects.requireNonNull(entry.structure)).toList();
        }
        return snapshot;
    }

    private static PhantomStructure create(ServerLevel level, StructureStart start) {
        List<AABB> pieces = start.getPieces().stream().map(piece -> AABB.of(piece.getBoundingBox())).toList();
        // StructureStart.getBoundingBox() is cached and can be outdated
        AABB box = pieces.stream().reduce(AABB::minmax).orElseThrow();
        String id = String.valueOf(level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getKey(start.getStructure()));
        return new PhantomStructure(id, box, pieces);
    }

    private record Key(Structure structure, long startPos) {}

    private static class Entry {
        private final LongOpenHashSet chunks = new LongOpenHashSet();
        private @Nullable PhantomStructure structure;
    }
}