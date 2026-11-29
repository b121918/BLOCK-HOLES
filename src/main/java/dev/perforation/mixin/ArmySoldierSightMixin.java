package dev.perforation.mixin;

import dev.perforation.ArmySight;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

@Pseudo
@Mixin(targets="com.stevesarmy.entity.SoldierEntity", remap=false)
abstract class ArmySoldierSightMixin extends PathfinderMob {
    protected ArmySoldierSightMixin(EntityType<? extends PathfinderMob> type, Level level) {
        super(type,level);
    }

    @Override public boolean hasLineOfSight(Entity target) {
        if (super.hasLineOfSight(target)) return true;
        return target instanceof LivingEntity living && distanceToSqr(living) < 128 * 128
                && ArmySight.eyeThroughHole(this,living,getEyePosition()) != null;
    }
}
