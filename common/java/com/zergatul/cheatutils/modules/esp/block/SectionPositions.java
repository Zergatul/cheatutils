package com.zergatul.cheatutils.modules.esp.block;

import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.BitSet;
import java.util.function.IntPredicate;

// Local indices use 12 bits: yyyy zzzz xxxx. Never expose a published array to a writer.
sealed interface SectionPositions {

    int size();
    boolean contains(int index);
    boolean visit(IntPredicate visitor);

    static @Nullable SectionPositions from(BitSet bits) {
        int count = bits.cardinality();
        if (count == 0) {
            return null;
        }
        if (count <= 5) {
            long packed = (long) count << 60;
            int shift = 0;
            for (int i = bits.nextSetBit(0); i >= 0; i = bits.nextSetBit(i + 1)) {
                packed |= (long) i << shift;
                shift += 12;
            }
            return new Small(packed);
        }
        if (count < 256) {
            short[] indices = new short[count];
            int j = 0;
            for (int i = bits.nextSetBit(0); i >= 0; i = bits.nextSetBit(i + 1)) {
                indices[j++] = (short) i;
            }
            return new Sparse(indices);
        }
        return new Dense(bits.toLongArray(), count);
    }

    record Small(long packed) implements SectionPositions {
        public int size() {
            return (int) (packed >>> 60);
        }

        public boolean contains(int index) {
            for (int i = 0; i < size(); i++) {
                if ((packed >>> (12 * i) & 4095) == index) {
                    return true;
                }
            }
            return false;
        }

        public boolean visit(IntPredicate visitor) {
            for (int i = 0; i < size(); i++) {
                if (!visitor.test((int) (packed >>> (12 * i)) & 4095)) {
                    return false;
                }
            }
            return true;
        }
    }

    final class Sparse implements SectionPositions {
        private final short[] indices;

        private Sparse(short[] indices) {
            this.indices = indices;
        }

        public int size() {
            return indices.length;
        }

        public boolean contains(int index) {
            return Arrays.binarySearch(indices, (short) index) >= 0;
        }

        public boolean visit(IntPredicate visitor) {
            for (short index : indices) {
                if (!visitor.test(index)) {
                    return false;
                }
            }
            return true;
        }
    }

    final class Dense implements SectionPositions {
        private final long[] words;
        private final int size;

        private Dense(long[] words, int size) {
            this.words = words;
            this.size = size;
        }

        public int size() {
            return size;
        }

        public boolean contains(int index) {
            int word = index >>> 6;
            return word < words.length && (words[word] & (1L << index)) != 0;
        }

        public boolean visit(IntPredicate visitor) {
            for (int i = 0; i < words.length; i++) {
                for (long word = words[i]; word != 0; word &= word - 1) {
                    if (!visitor.test(i * 64 + Long.numberOfTrailingZeros(word))) {
                        return false;
                    }
                }
            }
            return true;
        }
    }

    default BitSet mutableCopy() {
        if (this instanceof Dense dense) {
            return BitSet.valueOf(dense.words);
        }
        BitSet bits = new BitSet(4096);
        visit(index -> {
            bits.set(index);
            return true;
        });
        return bits;
    }
}
