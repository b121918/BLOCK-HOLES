package dev.perforation.mixin;

import com.stevesarmy.combat.ExposureCalculator;
import com.stevesarmy.combat.TargetAcquisition;
import com.stevesarmy.entity.SoldierEntity;
import com.stevesarmy.squad.SquadThreatIntel;
import dev.perforation.ArmySight;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets="com.stevesarmy.entity.ai.SoldierCombatGoal", remap=false)
abstract class ArmySuppressionMixin {
    @Shadow private java.util.UUID suppressionTargetUUID;
    @Shadow @Final private SoldierEntity soldier;
    @Unique private SquadThreatIntel holes$personalIntel;
    @Unique private long holes$nextCleanup;

    @Inject(method="getSquadIntel",at=@At("RETURN"),cancellable=true)
    private void holes$rememberSoloContacts(CallbackInfoReturnable<SquadThreatIntel> cir) {
        if (cir.getReturnValue() != null || soldier.getSquadId() != null) {
            holes$personalIntel = null;
            return;
        }
        if (holes$personalIntel == null) holes$personalIntel = new SquadThreatIntel();
        long now = soldier.level().getGameTime();
        if (now >= holes$nextCleanup) {
            holes$personalIntel.tickCleanup(now);
            holes$nextCleanup = now + 20;
        }
        cir.setReturnValue(holes$personalIntel);
    }

    @Redirect(method={"getAttackSuppressionAim","trySuppressireFire","advanceMgSuppressionRotation"},
            at=@At(value="INVOKE",target="Lcom/stevesarmy/combat/TargetAcquisition;hasNearLineOfSightToPosition(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/phys/Vec3;D)Z"))
    private boolean holes$assessContact(LivingEntity observer, Vec3 position, double tolerance) {
        return TargetAcquisition.hasNearLineOfSightToPosition(observer,position,tolerance)
                || ArmySight.rememberedLane(observer,observer.getEyePosition(),position);
    }

    @Redirect(method="trySuppressireFire",at=@At(value="INVOKE",
            target="Lcom/stevesarmy/combat/ExposureCalculator;hasFreshBulletLaneTo(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/entity/LivingEntity;)Z"))
    private boolean holes$finalShot(Vec3 from, Vec3 to, LivingEntity observer) {
        if (suppressionTargetUUID != null) return ArmySight.rememberedLane(observer,from,to);
        return ExposureCalculator.hasFreshBulletLaneTo(from,to,observer);
    }
}
