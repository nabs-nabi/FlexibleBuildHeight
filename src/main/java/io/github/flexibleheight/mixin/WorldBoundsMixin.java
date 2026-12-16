package io.github.flexibleheight.mixin;

import io.github.flexibleheight.BuildHeight.Range;
import io.github.flexibleheight.BuildHeight.WorldBounds;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ServerLevel.class)
abstract class WorldBoundsMixin implements WorldBounds {
    @Unique
    private Range flexibleHeight$bounds;

    @Override
    public Range flexibleHeight$getBounds() {
        return flexibleHeight$bounds;
    }

    @Override
    public void flexibleHeight$setBounds(Range range) {
        flexibleHeight$bounds = range;
    }
}
