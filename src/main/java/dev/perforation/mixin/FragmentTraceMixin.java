package dev.perforation.mixin;

import com.tacz.guns.entity.EntityKineticBullet.EntityResult;
import com.tacz.guns.util.EntityUtil;
import dev.perforation.FragmentEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = EntityUtil.class, remap = false)
public class FragmentTraceMixin {
   @Inject(method = "getHitResult", at = @At("HEAD"), cancellable = true)
   private static void holes$fragment(Projectile bullet, Entity target, Vec3 from, Vec3 to, CallbackInfoReturnable<EntityResult> ci) {
      if (target instanceof FragmentEntity piece) {
         Vec3 point = piece.clip(from, to);
         ci.setReturnValue(point == null ? null : new EntityResult(piece, point, false));
      }
   }
}
