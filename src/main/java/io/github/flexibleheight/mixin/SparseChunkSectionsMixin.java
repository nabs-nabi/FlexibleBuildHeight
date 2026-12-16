package io.github.flexibleheight.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import io.github.flexibleheight.SparseSections;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChunkAccess.class)
abstract class SparseChunkSectionsMixin {
    // Direct palette edits bypass LevelChunk.setBlockState and its copy-on-write hook.
    @Unique
    private static final boolean flexibleHeight$AXIOM = FabricLoader.getInstance().isModLoaded("axiom");

    @WrapOperation(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/ChunkAccess;replaceMissingSections(Lnet/minecraft/world/level/chunk/PalettedContainerFactory;[Lnet/minecraft/world/level/chunk/LevelChunkSection;)V"))
    private void flexibleHeight$initializeSections(PalettedContainerFactory factory, LevelChunkSection[] sections,
            Operation<Void> original, @Local(argsOnly = true) LevelHeightAccessor height) {
        if (!flexibleHeight$AXIOM && (Object) this instanceof LevelChunk
                && (height.getMinSectionY() < -4 || height.getMaxSectionY() >= 20)
                && height.getMinSectionY() <= -4 && height.getMaxSectionY() >= 19) {
            SparseSections.initialize(factory, sections, height.getMinSectionY());
        } else {
            original.call(factory, sections);
        }
    }

    // 26.3 can fill a chunk's biome palettes in place. In 26.4 noise biomes are handled separately.
    @WrapOperation(method = "fillBiomesFromNoise", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/ChunkAccess;getSection(I)Lnet/minecraft/world/level/chunk/LevelChunkSection;"))
    private LevelChunkSection flexibleHeight$biomesForWrite(ChunkAccess chunk, int index,
            Operation<LevelChunkSection> original) {
        return SparseSections.writable(chunk.getSections(), index, original.call(chunk, index));
    }
}
