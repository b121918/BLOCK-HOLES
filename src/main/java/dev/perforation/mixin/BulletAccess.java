package dev.perforation.mixin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import com.tacz.guns.entity.EntityKineticBullet;
@Mixin(value=EntityKineticBullet.class, remap=false)
public interface BulletAccess {
    @Accessor("explosion") boolean holes$isExplosive();
}
