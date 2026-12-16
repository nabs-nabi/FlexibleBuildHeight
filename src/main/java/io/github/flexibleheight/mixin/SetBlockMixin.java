package io.github.flexibleheight.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.flexibleheight.BuildHeight;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.server.commands.SetBlockCommand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SetBlockCommand.class)
abstract class SetBlockMixin {
    @Inject(method = "setBlock", at = @At("HEAD"))
    private static void flexibleHeight$check(CallbackInfoReturnable<Integer> callback,
            @Local(argsOnly = true) CommandSourceStack source, @Local(argsOnly = true) BlockPos pos)
            throws CommandSyntaxException {
        BuildHeight.check(source, pos.getY(), pos.getY());
    }
}
