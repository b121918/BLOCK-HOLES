package dev.perforation.mixin;

import dev.perforation.Scars;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelChunk.class)
public abstract class ChunkMixin {
    @Inject(method="setBlockState", at=@At("RETURN"))
    private void holes$onChange(BlockPos pos, BlockState state, boolean moved, CallbackInfoReturnable<BlockState> ci) {
        var old = ci.getReturnValue();
        if (old != null && old != state) Scars.clear((LevelChunk)(Object)this, pos);
    }
}
