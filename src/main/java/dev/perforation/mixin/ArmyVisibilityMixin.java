package dev.perforation.mixin;

import dev.perforation.ArmySight;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Pseudo
@Mixin(targets="com.stevesarmy.combat.VisibilityRay", remap=false)
abstract class ArmyVisibilityMixin {
    @Redirect(method={"traceUncached","blockHit"}, require=2, at=@At(value="INVOKE",
            target="Lnet/minecraft/world/level/block/state/BlockState;getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/shapes/VoxelShape;"))
    private static VoxelShape holes$remainingBlock(BlockState state, BlockGetter level, BlockPos pos) {
        return ArmySight.collision(state,level,pos);
    }
}
