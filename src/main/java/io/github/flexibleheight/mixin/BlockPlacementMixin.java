package io.github.flexibleheight.mixin;

import io.github.flexibleheight.BuildHeight;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockItem.class)
abstract class BlockPlacementMixin {
    @Inject(method = "canPlace", at = @At("HEAD"), cancellable = true)
    private void flexibleHeight$check(BlockPlaceContext context, BlockState state,
            CallbackInfoReturnable<Boolean> callback) {
        if (context.getLevel() instanceof ServerLevel level) {
            int y = context.getClickedPos().getY();
            boolean twoBlocks = state.getBlock() instanceof DoorBlock || state.getBlock() instanceof DoublePlantBlock;
            Component message = BuildHeight.rejection(level, y, twoBlocks ? y + 1 : y);
            if (message != null) {
                Player player = context.getPlayer();
                if (player != null) {
                    player.sendOverlayMessage(message);
                }
                callback.setReturnValue(false);
            }
        }
    }
}
