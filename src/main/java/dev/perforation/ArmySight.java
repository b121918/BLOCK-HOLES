package dev.perforation;

import com.stevesarmy.combat.VisibilityRay;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class ArmySight {
    private static final float HARD_COVER = 25;
    private static final ThreadLocal<Boolean> SUPPRESSING = new ThreadLocal<>();
    private static final ThreadLocal<EyeTrace> EYE_TRACE = new ThreadLocal<>();

    private static final class EyeTrace {
        final Vec3 from, to;
        boolean crossedHole;
        EyeTrace(Vec3 from, Vec3 to) { this.from=from; this.to=to; }
    }

    public static VisibilityRay.Result eyeThroughHole(LivingEntity observer, LivingEntity target, Vec3 from) {
        if (observer == null || target == null || observer.level() != target.level()) return null;
        if (!(observer.level() instanceof ServerLevel level) || !Recovery.hasDamage(level)) return null;
        var trace = new EyeTrace(from,target.getEyePosition());
        EYE_TRACE.set(trace);
        try {
            var result = VisibilityRay.traceFresh(observer.level(),from,trace.to,observer);
            return result.hasContact() && trace.crossedHole ? result : null;
        } finally {
            EYE_TRACE.remove();
        }
    }

    public static boolean rememberedLane(LivingEntity observer, Vec3 from, Vec3 to) {
        if (observer == null || to == null) return false;
        // This uncached query belongs only to a suppression plan. Never publish it to perception.
        SUPPRESSING.set(true);
        try {
            return VisibilityRay.traceFresh(observer.level(),from,to,observer).hasContact();
        } finally {
            SUPPRESSING.remove();
        }
    }

    public static VoxelShape collision(BlockState state, BlockGetter view, BlockPos pos) {
        VoxelShape original = state.getCollisionShape(view,pos);
        if (original.isEmpty() || !(view instanceof ServerLevel level)) return original;
        if (SUPPRESSING.get() != null && !state.hasBlockEntity() && state.getRenderShape() == RenderShape.MODEL) {
            float hardness = state.getDestroySpeed(level,pos);
            if (hardness >= 0 && hardness < HARD_COVER) return Shapes.empty();
        }
        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4,pos.getZ() >> 4);
        if (chunk == null || !chunk.hasData(ModHoles.SCARS)) return original;
        var scar = chunk.getData(ModHoles.SCARS).entries.get(pos.asLong());
        if (scar == null || scar.holes.isEmpty() || scar.removedState != null) return original;
        var trace = EYE_TRACE.get();
        if (trace != null && !trace.crossedHole)
            trace.crossedHole = original.clip(trace.from,trace.to,pos) != null;
        return scar.remainingShape(original);
    }
}
