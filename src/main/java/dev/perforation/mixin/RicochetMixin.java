package dev.perforation.mixin;

import com.tacz.guns.entity.EntityKineticBullet;
import dev.perforation.Impacts;
import dev.perforation.HolesNetwork;
import dev.perforation.Ricochet;
import dev.perforation.RicochetMotion;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.At.Shift;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = EntityKineticBullet.class, remap = false)
public abstract class RicochetMixin implements Ricochet.Flight {
   @Unique
   private Vec3 holes$outgoing;
   @Unique
   private boolean holes$bounced;
   @Unique
   private boolean holes$atContact;
   @Unique
   private double holes$priorSpent;

   @Override
   public boolean holes$hasBounced() {
      return this.holes$bounced;
   }

   @Override
   public void holes$prepareBounce(Vec3 velocity, double spent) {
      this.holes$outgoing = velocity;
      this.holes$priorSpent = spent;
   }

   @Inject(method = "onHitBlock", at = @At(value = "INVOKE", target = "Lcom/tacz/guns/entity/EntityKineticBullet;m_146870_()V", ordinal = 1), cancellable = true)
   private void holes$turn(BlockHitResult hit, Vec3 from, Vec3 end, CallbackInfo ci) {
      if (this.holes$outgoing != null) {
         EntityKineticBullet bullet = (EntityKineticBullet)(Object)this;
         Vec3 position = hit.getLocation().relative(hit.getDirection(), 1.0E-4);
         bullet.setPos(position);
         bullet.setDeltaMovement(this.holes$outgoing);
         Impacts.restartAfterBounce(bullet);
         this.holes$bounced = true;
         this.holes$atContact = true;
         HolesNetwork.sendRicochet(bullet, new RicochetMotion(bullet.getId(), position, this.holes$outgoing));
         this.holes$outgoing = null;
         ci.cancel();
      }
   }

   @Inject(
      method = {"tick", "m_8119_"},
      at = @At(value = "INVOKE", target = "Lcom/tacz/guns/entity/EntityKineticBullet;onBulletTick()V", shift = Shift.AFTER),
      cancellable = true
   )
   private void holes$finishContactTick(CallbackInfo ci) {
      this.holes$outgoing = null;
      if (this.holes$atContact) {
         this.holes$atContact = false;
         ci.cancel();
      }
   }

   @Inject(method = "getDamage", at = @At("RETURN"), cancellable = true)
   private void holes$retainedDamage(Vec3 point, CallbackInfoReturnable<Float> ci) {
      if (this.holes$bounced) {
         ci.setReturnValue((float)(0.5 * Math.max(0.0, ((Float)ci.getReturnValue()).floatValue() - this.holes$priorSpent)));
      }
   }
}
