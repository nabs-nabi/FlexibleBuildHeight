package io.github.flexibleheight;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.Holder;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.Strategy;

public final class SparseSections {
    private static final Map<PalettedContainerFactory, SharedEmpty> DEFAULTS = new WeakHashMap<>();

    private SparseSections() {}

    public static void initialize(PalettedContainerFactory factory, LevelChunkSection[] sections,
            int minSectionY) {
        SharedEmpty empty;
        synchronized (DEFAULTS) {
            empty = DEFAULTS.computeIfAbsent(factory, SharedEmpty::new);
        }
        for (int index = 0; index < sections.length; index++) {
            int sectionY = minSectionY + index;
            LevelChunkSection existing = sections[index];
            if (sectionY >= -4 && sectionY < 20) {
                if (existing == null) {
                    sections[index] = new LevelChunkSection(factory);
                }
            } else if (existing == null || empty.matches(existing)) {
                sections[index] = empty;
            }
        }
    }

    public static boolean isShared(LevelChunkSection section) {
        return section instanceof SharedEmpty;
    }

    public static LevelChunkSection writable(LevelChunkSection[] sections, int index, LevelChunkSection section) {
        if (section instanceof SharedEmpty) {
            LevelChunkSection copy = section.copy();
            copy.recalcBlockCounts();
            sections[index] = copy;
            return copy;
        }
        return section;
    }

    public static boolean matchesShared(LevelChunkSection shared, LevelChunkSection candidate) {
        return shared instanceof SharedEmpty empty && empty.matches(candidate);
    }

    private static final class SharedEmpty extends LevelChunkSection {
        private final BlockState defaultBlock;
        private final Holder<Biome> defaultBiome;

        private SharedEmpty(PalettedContainerFactory factory) {
            super(new ReadOnlyPalette<>(factory.defaultBlockState(), factory.blockStatesStrategy()),
                    new ReadOnlyPalette<>(factory.defaultBiome(), factory.biomeStrategy()));
            this.defaultBlock = factory.defaultBlockState();
            this.defaultBiome = factory.defaultBiome();
        }

        private boolean matches(LevelChunkSection section) {
            return section == this || (section.hasOnlyAir() && !section.hasFluid()
                    && !section.maybeHas(state -> state.isAir() && state != this.defaultBlock)
                    && !section.getBiomes().maybeHas(biome -> biome != this.defaultBiome));
        }

        @Override
        public void read(FriendlyByteBuf buffer) {
            throw new UnsupportedOperationException("Materialize the empty section before reading packet data");
        }

        @Override
        public void readBiomes(FriendlyByteBuf buffer) {
            throw new UnsupportedOperationException("Materialize the empty section before reading biome data");
        }

        @Override
        public void fillBiomesFromNoise(BiomeResolver resolver, int x, int y, int z) {
            throw new UnsupportedOperationException("Materialize the empty section before filling biomes");
        }

        @Override
        public void recalcBlockCounts() {
            // The default block palette is immutable and always empty.
        }
    }

    private static final class ReadOnlyPalette<T> extends PalettedContainer<T> {
        private ReadOnlyPalette(T value, Strategy<T> strategy) {
            super(value, strategy);
        }

        @Override
        public void acquire() {}

        @Override
        public void release() {}

        @Override
        public int onResize(int bits, T value) {
            throw readOnly();
        }

        @Override
        public void set(int x, int y, int z, T value) {
            throw readOnly();
        }

        @Override
        public T getAndSet(int x, int y, int z, T value) {
            throw readOnly();
        }

        @Override
        public T getAndSetUnchecked(int x, int y, int z, T value) {
            throw readOnly();
        }

        @Override
        public void read(FriendlyByteBuf buffer) {
            throw readOnly();
        }

        private static UnsupportedOperationException readOnly() {
            return new UnsupportedOperationException("Materialize the shared empty chunk section before writing");
        }
    }
}
