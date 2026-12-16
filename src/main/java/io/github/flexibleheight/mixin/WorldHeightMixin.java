package io.github.flexibleheight.mixin;

import io.github.flexibleheight.WorldHeightDetection;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.WritableRegistry;
import net.minecraft.resources.RegistryLoadTask;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.dimension.DimensionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(RegistryLoadTask.class)
abstract class WorldHeightMixin {
    @Redirect(method = "lambda$registerElements$1", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/core/WritableRegistry;register(Lnet/minecraft/resources/ResourceKey;Ljava/lang/Object;Lnet/minecraft/core/RegistrationInfo;)Lnet/minecraft/core/Holder$Reference;"))
    private <T> Holder.Reference<T> flexibleHeight$register(WritableRegistry<T> registry,
            ResourceKey<T> key, T value, RegistrationInfo info) {
        if ((key.equals(BuiltinDimensionTypes.OVERWORLD) || key.equals(BuiltinDimensionTypes.OVERWORLD_CAVES))
                && value instanceof DimensionType type
                && (Object) this instanceof WorldRegistryResources resources) {
            WorldHeightDetection detection = WorldHeightDetection.LOADS.get(resources.flexibleHeight$getResourceManager());
            WorldHeightDetection.Geometry geometry = detection == null ? null : detection.geometry(type.minY(), type.height());
            if (geometry == null) {
                return registry.register(key, value, info);
            }
            DimensionType expanded = new DimensionType(type.hasFixedTime(), type.hasSkyLight(), type.hasCeiling(),
                    type.hasEnderDragonFight(), type.coordinateScale(),
                    geometry.minY(), geometry.height(), geometry.logicalHeight(),
                    type.infiniburn(), type.ambientLight(), type.monsterSettings(), type.skybox(),
                    type.cardinalLightType(), type.attributes(), type.timelines(), type.defaultClock());
            @SuppressWarnings("unchecked")
            T replacement = (T) expanded;
            return registry.register(key, replacement, new RegistrationInfo(Optional.empty(), info.lifecycle()));
        }
        return registry.register(key, value, info);
    }
}
