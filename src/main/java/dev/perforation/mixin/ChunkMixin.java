package dev.perforation.mixin;

import dev.perforation.Scars;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = LevelChunk.class, remap = false)
public abstract class ChunkMixin {
   @Inject(method = {"setBlockState", "m_6978_"}, at = @At("RETURN"))
   private void holes$onChange(BlockPos pos, BlockState state, boolean moved, CallbackInfoReturnable<BlockState> ci) {
      BlockState old = (BlockState)ci.getReturnValue();
      if (old != null && old != state) {
         Scars.clear((LevelChunk)(Object)this, pos);
      }
   }
}
