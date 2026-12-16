package io.github.flexibleheight.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import io.github.flexibleheight.SparseSections;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelChunk.class)
abstract class LevelChunkSectionsMixin {
    @Unique
    private static final boolean flexibleHeight$LITHIUM = FabricLoader.getInstance().isModLoaded("lithium");

    @WrapOperation(method = "setBlockState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/LevelChunk;getSection(I)Lnet/minecraft/world/level/chunk/LevelChunkSection;"))
    private LevelChunkSection flexibleHeight$sectionForWrite(LevelChunk chunk, int index,
            Operation<LevelChunkSection> original, @Local(argsOnly = true) BlockState state) {
        LevelChunkSection section = original.call(chunk, index);
        // Vanilla returns immediately when asked to set air in an empty section.
        return state.isAir() ? section : SparseSections.writable(chunk.getSections(), index, section);
    }

    @WrapOperation(method = "replaceWithPacketData", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/LevelChunkSection;read(Lnet/minecraft/network/FriendlyByteBuf;)V"))
    private void flexibleHeight$readPacket(LevelChunkSection section, FriendlyByteBuf buffer,
            Operation<Void> original, @Local LevelChunkSection[] sections, @Local(ordinal = 3) int index,
            @Share("scratch") LocalRef<LevelChunkSection> scratch) {
        flexibleHeight$decode(section, buffer, original, sections, index, scratch, true);
    }

    @WrapOperation(method = "replaceBiomes", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/LevelChunkSection;readBiomes(Lnet/minecraft/network/FriendlyByteBuf;)V"))
    private void flexibleHeight$readBiomes(LevelChunkSection section, FriendlyByteBuf buffer,
            Operation<Void> original, @Local LevelChunkSection[] sections, @Local(ordinal = 1) int index,
            @Share("scratch") LocalRef<LevelChunkSection> scratch) {
        flexibleHeight$decode(section, buffer, original, sections, index, scratch, false);
    }

    @Unique
    private static void flexibleHeight$decode(LevelChunkSection section, FriendlyByteBuf buffer,
            Operation<Void> original, LevelChunkSection[] sections, int index, LocalRef<LevelChunkSection> scratch,
            boolean fullPacket) {
        if (!SparseSections.isShared(section)) {
            original.call(section, buffer);
            if (fullPacket && flexibleHeight$LITHIUM) {
                // Packet reads replace the palette without rebuilding Lithium's random-ticking index.
                section.recalcBlockCounts();
            }
            return;
        }

        LevelChunkSection decoded = scratch.get();
        if (decoded == null) {
            decoded = section.copy();
        }
        original.call(decoded, buffer);
        if (SparseSections.matchesShared(section, decoded)) {
            scratch.set(decoded);
        } else {
            if (flexibleHeight$LITHIUM) {
                decoded.recalcBlockCounts();
            }
            sections[index] = decoded;
            scratch.set(null);
        }
    }
}
