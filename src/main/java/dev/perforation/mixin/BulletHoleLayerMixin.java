package dev.perforation.mixin;

import com.tacz.guns.client.particle.BulletHoleParticle;
import net.minecraft.client.particle.ParticleRenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = BulletHoleParticle.class, remap = false)
public abstract class BulletHoleLayerMixin {
   @Inject(method = {"getRenderType", "m_7556_"}, at = @At("HEAD"), cancellable = true)
   private void holes$hideDecal(CallbackInfoReturnable<ParticleRenderType> result) {
      result.setReturnValue(ParticleRenderType.NO_RENDER);
   }
}
