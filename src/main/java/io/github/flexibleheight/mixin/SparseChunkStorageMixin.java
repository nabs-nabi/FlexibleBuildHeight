package io.github.flexibleheight.mixin;

import com.llamalad7.mixinextras.injector.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.serialization.Codec;
import java.util.Arrays;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.level.chunk.storage.SerializableChunkData.SectionData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(SerializableChunkData.class)
abstract class SparseChunkStorageMixin {
    @Shadow
    public abstract PalettedContainerFactory containerFactory();

    @Shadow
    public abstract int minSectionY();

    @WrapOperation(method = "copyOf", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/LevelChunkSection;copy()Lnet/minecraft/world/level/chunk/LevelChunkSection;"))
    private static LevelChunkSection flexibleHeight$copySection(LevelChunkSection section,
            Operation<LevelChunkSection> original, @Local(argsOnly = true) ServerLevel level,
            @Local(ordinal = 0) int sectionY) {
        if (flexibleHeight$isExtension(level.getMinSectionY(), sectionY)
                && flexibleHeight$isDefaultAir(section)
                && !section.getBiomes().maybeHas(biome -> biome != level.palettedContainerFactory().defaultBiome())) {
            // A missing palette decodes to the factory defaults. The light layers are held separately.
            return null;
        }
        return original.call(section);
    }

    @WrapWithCondition(method = "write", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/nbt/CompoundTag;store(Ljava/lang/String;Lcom/mojang/serialization/Codec;Ljava/lang/Object;)V"))
    private boolean flexibleHeight$writePalette(CompoundTag tag, String key, Codec<?> codec, Object palette,
            @Local SectionData section) {
        if (!flexibleHeight$isExtension(this.minSectionY(), section.y())
                || !flexibleHeight$isDefaultAir(section.chunkSection())) {
            return true;
        }
        // Keep real biome data even if this section contains no blocks. Vanilla supplies either missing palette.
        return !key.equals("block_states") && section.chunkSection().getBiomes()
                .maybeHas(biome -> biome != this.containerFactory().defaultBiome());
    }

    @ModifyVariable(method = "parse", at = @At("HEAD"), argsOnly = true)
    private static CompoundTag flexibleHeight$rebaseChunk(CompoundTag tag,
            @Local(argsOnly = true) LevelHeightAccessor height) {
        int oldMin = tag.getIntOr("yPos", height.getMinSectionY());
        int offset = oldMin - height.getMinSectionY();
        if (offset <= 0 || offset >= height.getSectionsCount()) {
            return tag;
        }
        CompoundTag rebased = tag.copy();
        rebased.putInt("yPos", height.getMinSectionY());
        rebased.remove("Heightmaps");
        rebased.remove("isLightOn");

        ListTag postProcessing = rebased.getListOrEmpty("PostProcessing");
        if (!postProcessing.isEmpty()) {
            for (int i = 0; i < offset; i++) {
                postProcessing.add(0, new ListTag());
            }
        }
        rebased.getCompound("UpgradeData").flatMap(data -> data.getCompound("Indices")).ifPresent(indices -> {
            CompoundTag shifted = new CompoundTag();
            indices.entrySet().forEach(entry ->
                    shifted.put(Integer.toString(Integer.parseInt(entry.getKey()) + offset), entry.getValue()));
            rebased.getCompoundOrEmpty("UpgradeData").put("Indices", shifted);
        });
        return rebased;
    }

    @WrapOperation(method = "parse", at = @At(value = "NEW",
            target = "(ILnet/minecraft/world/level/chunk/LevelChunkSection;Lnet/minecraft/world/level/chunk/DataLayer;Lnet/minecraft/world/level/chunk/DataLayer;)Lnet/minecraft/world/level/chunk/storage/SerializableChunkData$SectionData;"))
    private static SectionData flexibleHeight$compactLights(int sectionY, LevelChunkSection section,
            DataLayer blockLight, DataLayer skyLight, Operation<SectionData> original,
            @Local(argsOnly = true) LevelHeightAccessor height) {
        if (flexibleHeight$isExtension(height.getMinSectionY(), sectionY)) {
            blockLight = flexibleHeight$compact(blockLight);
            skyLight = flexibleHeight$compact(skyLight);
        }
        return original.call(sectionY, section, blockLight, skyLight);
    }

    @Unique
    private static DataLayer flexibleHeight$compact(DataLayer layer) {
        if (layer == null || layer.isDefinitelyHomogenous()) {
            return layer;
        }
        byte[] data = layer.getData();
        int value = data[0] & 15;
        // Vanilla treats a compact zero layer as absent on the next save.
        if (value != 0 && (data[0] & 255) == (value | value << 4)
                && Arrays.equals(data, 0, data.length - 1, data, 1, data.length)) {
            return new DataLayer(value);
        }
        return layer;
    }

    @Unique
    private static boolean flexibleHeight$isDefaultAir(LevelChunkSection section) {
        return section.hasOnlyAir() && !section.hasFluid()
                && !section.maybeHas(state -> state.isAir() && state != Blocks.AIR.defaultBlockState());
    }

    @Unique
    private static boolean flexibleHeight$isExtension(int minSectionY, int sectionY) {
        return minSectionY <= -4 && (sectionY < -4 || sectionY >= 20);
    }
}
