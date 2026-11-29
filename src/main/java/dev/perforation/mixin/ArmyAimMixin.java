package dev.perforation.mixin;

import com.stevesarmy.combat.DetectionViewpoint;
import com.stevesarmy.combat.ExposureCalculator.AimPointResult;
import com.stevesarmy.combat.ExposureCalculator.AimPointType;
import dev.perforation.ArmySight;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets="com.stevesarmy.combat.ExposureCalculator", remap=false)
abstract class ArmyAimMixin {
    @Inject(method="calculateExposureUncached",at=@At("RETURN"),cancellable=true)
    private static void holes$countVisibleEye(LivingEntity observer, LivingEntity target, CallbackInfoReturnable<Integer> result) {
        if (result.getReturnValue() == 0 && ArmySight.eyeThroughHole(observer,target,DetectionViewpoint.getEyePosition(observer)) != null)
            result.setReturnValue(1);
    }

    @Inject(method="getBestAimPointFrom(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/core/BlockPos;)Lcom/stevesarmy/combat/ExposureCalculator$AimPointResult;",at=@At("RETURN"),cancellable=true)
    private static void holes$selectEye(Vec3 from, LivingEntity target, LivingEntity observer, BlockPos skip, CallbackInfoReturnable<AimPointResult> result) {
        holes$tryEye(from,observer,target,result);
    }

    @Inject(method="getBestFreshFiringAimPoint",at=@At("RETURN"),cancellable=true)
    private static void holes$recheckEye(LivingEntity observer, LivingEntity target, CallbackInfoReturnable<AimPointResult> result) {
        holes$tryEye(observer.getEyePosition(),observer,target,result);
    }

    @Unique private static void holes$tryEye(Vec3 from, LivingEntity observer, LivingEntity target, CallbackInfoReturnable<AimPointResult> result) {
        if (result.getReturnValue().canShoot()) return;
        var visible = ArmySight.eyeThroughHole(observer,target,from);
        if (visible != null)
            result.setReturnValue(new AimPointResult(target.getEyePosition(),AimPointType.HEAD,true,true,visible.concealment()));
    }
}
