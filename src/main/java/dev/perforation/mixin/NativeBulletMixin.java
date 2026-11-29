package dev.perforation.mixin;

import com.tacz.guns.entity.EntityKineticBullet;
import com.tacz.guns.util.block.BlockRayTrace;
import dev.perforation.Impacts;
import net.minecraft.core.BlockPos;
import dev.perforation.PassedBlockRay;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = EntityKineticBullet.class, remap = false)
public abstract class NativeBulletMixin {
    @Shadow protected abstract void onBulletTick();
    @Unique private Vec3 holes$nextStart;
    @Unique private BlockPos holes$passed;
    @Unique private boolean holes$continuing;

    // TaCZ orders entity hits before each blocking face. Run its remaining segment
    // only after that face was reached and its cancellable hit event was accepted.
    @Inject(method = "onHitBlock", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/projectile/Projectile;onHitBlock(Lnet/minecraft/world/phys/BlockHitResult;)V"), cancellable = true)
    private void holes$hit(BlockHitResult hit, Vec3 from, Vec3 clippedEnd, CallbackInfo ci) {
        var bullet = (EntityKineticBullet)(Object)this;
        Vec3 end = bullet.position().add(bullet.getDeltaMovement());
        var ray = new ClipContext(from, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, bullet);
        if (Boolean.TRUE.equals(Impacts.hit(bullet, ray, hit, bullet.level().getBlockState(hit.getBlockPos()), null))) {
            if (hit.getLocation().distanceToSqr(end) > 1e-14) {
                holes$nextStart = hit.getLocation().add(bullet.getDeltaMovement().normalize().scale(1e-7));
                holes$passed = hit.getBlockPos().immutable();
            }
            ci.cancel();
        }
    }

    @ModifyVariable(method = "onBulletTick", at = @At("STORE"), ordinal = 0)
    private Vec3 holes$start(Vec3 original) {
        return holes$continuing ? holes$nextStart : original;
    }

    @Redirect(method = "onBulletTick", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/phys/Vec3;add(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 holes$end(Vec3 from, Vec3 velocity) {
        return (holes$continuing ? ((EntityKineticBullet)(Object)this).position() : from).add(velocity);
    }

    @Redirect(method = "onBulletTick", at = @At(value = "INVOKE",
        target = "Lcom/tacz/guns/util/block/BlockRayTrace;rayTraceBlocks(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/ClipContext;)Lnet/minecraft/world/phys/BlockHitResult;"))
    private BlockHitResult holes$trace(Level level, ClipContext ray) {
        if (holes$continuing) {
            ray = new PassedBlockRay(ray, (EntityKineticBullet)(Object)this, holes$passed);
            holes$nextStart = null;
        }
        return BlockRayTrace.rayTraceBlocks(level, ray);
    }

    @Inject(method = "onBulletTick", at = @At("RETURN"))
    private void holes$remaining(CallbackInfo ci) {
        if (holes$continuing || holes$nextStart == null) return;
        holes$continuing = true;
        try {
            while (holes$nextStart != null && !((EntityKineticBullet)(Object)this).isRemoved()) onBulletTick();
        } finally {
            holes$continuing = false;
            holes$nextStart = null;
            holes$passed = null;
        }
    }
}
