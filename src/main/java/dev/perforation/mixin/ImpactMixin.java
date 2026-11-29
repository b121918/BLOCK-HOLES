package dev.perforation.mixin;

import com.tacz.guns.entity.EntityKineticBullet;
import dev.perforation.Impacts;
import me.muksc.tacztweaks.feature.datapack.legacy.manager.BulletParticlesManager;
import me.muksc.tacztweaks.feature.datapack.legacy.manager.BulletSoundsManager;
import me.muksc.tacztweaks.feature.raytracer.BulletHandler.InteractionResult;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets="me.muksc.tacztweaks.feature.raytracer.BulletHandler", remap=false)
public abstract class ImpactMixin {
    @Inject(method="onHitBlock", at=@At("HEAD"), cancellable=true)
    private void holes$impact(BlockHitResult hit, BlockState state, EntityKineticBullet bullet, ClipContext ray, CallbackInfoReturnable<Boolean> ci) {
        Boolean pass = Impacts.hit(bullet, ray, hit, state, (passed, destroyed, b, contact, material) -> {
            var impact = new InteractionResult(passed, destroyed);
            BulletParticlesManager.INSTANCE.handleBlockParticle(impact, b, contact, material);
            BulletSoundsManager.INSTANCE.handleBlockSound(impact, b, contact, material);
        });
        if (pass != null) ci.setReturnValue(pass);
    }
}
