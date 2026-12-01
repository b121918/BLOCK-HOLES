package dev.perforation.mixin;

import com.tacz.guns.entity.EntityKineticBullet;
import com.tacz.guns.util.block.BlockRayTrace;
import dev.perforation.Impacts;
import dev.perforation.PassedBlockRay;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = EntityKineticBullet.class, remap = false)
public abstract class NativeBulletMixin {
   @Unique
   private Vec3 holes$nextStart;
   @Unique
   private BlockPos holes$passed;
   @Unique
   private boolean holes$continuing;

   @Shadow
   protected abstract void onBulletTick();

   @Inject(
      method = "onHitBlock",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/projectile/Projectile;m_8060_(Lnet/minecraft/world/phys/BlockHitResult;)V"),
      cancellable = true
   )
   private void holes$hit(BlockHitResult hit, Vec3 from, Vec3 clippedEnd, CallbackInfo ci) {
      EntityKineticBullet bullet = (EntityKineticBullet)(Object)this;
      Vec3 end = bullet.position().add(bullet.getDeltaMovement());
      ClipContext ray = new ClipContext(from, end, Block.COLLIDER, Fluid.NONE, bullet);
      if (Boolean.TRUE.equals(Impacts.hit(bullet, ray, hit, bullet.level().getBlockState(hit.getBlockPos()), null))) {
         if (hit.getLocation().distanceToSqr(end) > 1.0E-14) {
            this.holes$nextStart = hit.getLocation().add(bullet.getDeltaMovement().normalize().scale(1.0E-7));
            this.holes$passed = hit.getBlockPos().immutable();
         }

         ci.cancel();
      }
   }

   @ModifyVariable(method = "onBulletTick", at = @At("STORE"), ordinal = 0)
   private Vec3 holes$start(Vec3 original) {
      return this.holes$continuing ? this.holes$nextStart : original;
   }

   @Redirect(
      method = "onBulletTick",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;m_82549_(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;")
   )
   private Vec3 holes$end(Vec3 from, Vec3 velocity) {
      return (this.holes$continuing ? ((EntityKineticBullet)(Object)this).position() : from).add(velocity);
   }

   @Redirect(
      method = "onBulletTick",
      at = @At(
         value = "INVOKE",
         target = "Lcom/tacz/guns/util/block/BlockRayTrace;rayTraceBlocks(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/ClipContext;)Lnet/minecraft/world/phys/BlockHitResult;"
      )
   )
   private BlockHitResult holes$trace(Level level, ClipContext ray) {
      if (this.holes$continuing) {
         ray = new PassedBlockRay(ray, (EntityKineticBullet)(Object)this, this.holes$passed);
         this.holes$nextStart = null;
      }

      return BlockRayTrace.rayTraceBlocks(level, ray);
   }

   @Inject(method = "onBulletTick", at = @At("RETURN"))
   private void holes$remaining(CallbackInfo ci) {
      if (!this.holes$continuing && this.holes$nextStart != null) {
         this.holes$continuing = true;

         try {
            while (this.holes$nextStart != null && !((EntityKineticBullet)(Object)this).isRemoved()) {
               this.onBulletTick();
            }
         } finally {
            this.holes$continuing = false;
            this.holes$nextStart = null;
            this.holes$passed = null;
         }
      }
   }
}
