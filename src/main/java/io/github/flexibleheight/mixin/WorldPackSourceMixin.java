package io.github.flexibleheight.mixin;

import io.github.flexibleheight.WorldHeightDetection;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess;
import net.minecraft.world.level.storage.LevelResource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPacksSource.class)
abstract class WorldPackSourceMixin {
    @Inject(method = "createPackRepository(Lnet/minecraft/world/level/storage/LevelStorageSource$LevelStorageAccess;)Lnet/minecraft/server/packs/repository/PackRepository;", at = @At("RETURN"))
    private static void flexibleHeight$bindWorld(LevelStorageAccess storage,
            CallbackInfoReturnable<PackRepository> callback) {
        WorldHeightDetection.WORLD_PATHS.put(callback.getReturnValue(),
                new WorldHeightDetection.WorldPaths(storage.getLevelPath(LevelResource.ROOT),
                        storage.getDimensionPath(Level.OVERWORLD).resolve("region")));
    }
}
