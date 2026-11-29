package dev.perforation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class PassedBlockRay extends ClipContext {
    private final BlockPos passed;

    public PassedBlockRay(ClipContext ray, Entity projectile, BlockPos passed) {
        super(ray.getFrom(), ray.getTo(), Block.COLLIDER, Fluid.NONE, projectile);
        this.passed = passed;
    }

    @Override
    public VoxelShape getBlockShape(BlockState state, BlockGetter level, BlockPos pos) {
        return pos.equals(passed) ? Shapes.empty() : super.getBlockShape(state, level, pos);
    }
}
