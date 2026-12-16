package io.github.flexibleheight.mixin;

import net.minecraft.resources.ResourceManagerRegistryLoadTask;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ResourceManagerRegistryLoadTask.class)
public interface WorldRegistryResources {
    @Accessor("resourceManager")
    ResourceManager flexibleHeight$getResourceManager();
}
