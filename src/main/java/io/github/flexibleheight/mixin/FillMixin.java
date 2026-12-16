package io.github.flexibleheight.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.flexibleheight.BuildHeight;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.commands.FillCommand;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FillCommand.class)
abstract class FillMixin {
    @Inject(method = "fillBlocks", at = @At("HEAD"))
    private static void flexibleHeight$check(CallbackInfoReturnable<Integer> callback,
            @Local(argsOnly = true) CommandSourceStack source, @Local(argsOnly = true) BoundingBox box)
            throws CommandSyntaxException {
        BuildHeight.check(source, box.minY(), box.maxY());
    }
}
