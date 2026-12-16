package io.github.flexibleheight.mixin;

import com.mojang.datafixers.util.Pair;
import io.github.flexibleheight.WorldHeightDetection;
import net.minecraft.server.WorldLoader;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.resources.CloseableResourceManager;
import net.minecraft.world.level.WorldDataConfiguration;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WorldLoader.PackConfig.class)
abstract class WorldPackConfigMixin {
    @Shadow public abstract PackRepository packRepository();
    @Shadow public abstract WorldDataConfiguration initialDataConfig();

    @Inject(method = "createResourceManager", at = @At("RETURN"))
    private void flexibleHeight$attachDetection(
            CallbackInfoReturnable<Pair<WorldDataConfiguration, CloseableResourceManager>> callback) {
        WorldHeightDetection.WorldPaths paths = WorldHeightDetection.WORLD_PATHS.get(this.packRepository());
        if (paths != null) {
            boolean legacy = this.initialDataConfig().dataPacks().getEnabled().contains("expanded_build_height");
            WorldHeightDetection.LOADS.put(callback.getReturnValue().getSecond(), new WorldHeightDetection(paths, legacy));
        }
    }
}
