package dev.perforation;

import com.tacz.guns.entity.EntityKineticBullet;
import dev.perforation.mixin.BulletAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;

public final class Impacts {
    private static final String SPENT = "visceral_block_holes:spent";
    private static final String PASSED = "visceral_block_holes:passed";

    @FunctionalInterface
    public interface Effects {
        void play(boolean passed, boolean destroyed, EntityKineticBullet bullet, BlockHitResult hit, BlockState state);
    }

    public static Boolean hit(EntityKineticBullet bullet, ClipContext ray, BlockHitResult hit, BlockState state, Effects effects) {
        if (!(bullet.level() instanceof ServerLevel level) || ((BulletAccess)bullet).holes$isExplosive()) return null;
        BlockPos pos = hit.getBlockPos();
        float hardness = state.getDestroySpeed(level,pos);
        if (hardness < 0 || state.hasBlockEntity() || state.getRenderShape()!=RenderShape.MODEL || !level.getWorldBorder().isWithinBounds(pos)) return null;
        var shape = state.getCollisionShape(level,pos);
        if (shape.isEmpty()) return null;
        var owner = bullet.getOwner();
        if (owner instanceof net.minecraft.world.entity.player.Player player && (!player.mayBuild() || !level.mayInteract(player,pos))) return null;

        Vec3 way = ray.getTo().subtract(ray.getFrom()).normalize();
        if (way.lengthSqr() < .5) return null;
        var chunk = level.getChunkAt(pos);
        long key = pos.asLong();
        var scars = chunk.getData(ModHoles.SCARS);
        var scar = scars.entries.get(key);
        if (scar != null && scar.recoverAt > 0 && scar.recoverAt <= level.getGameTime()) {
            Scars.clear(chunk,pos);
            scar = null;
        }
        if (scar == null) scar = new BlockScar();
        var holes = scar.holes;
        var solid = Grid.solid(shape);
        Vec3 start = hit.getLocation().subtract(Vec3.atLowerCornerOf(pos));
        double length = hit.getLocation().distanceTo(ray.getTo());
        var path = Grid.trace(solid, holes, start, way, 2.0, false, 0, 0);
        if (path.first() >= length) return true;

        double scale = woundScale(bullet);
        double powerPerDamage = 1.6 * (.8 * scale);
        var data = bullet.getPersistentData();
        boolean continuation = data.contains(PASSED) && data.getLong(PASSED) == key;
        boolean pass = continuation;
        Vec3 contact = start.add(way.scale(path.first()));
        var worldContact = contact.add(Vec3.atLowerCornerOf(pos));
        if (!continuation) {
            double spent = data.getDouble(SPENT);
            double damage = Math.max(0, bullet.getDamage(worldContact) - spent);
            double resistance = (12 + 10 * hardness) * path.thickness();
            if (damage > 0) {
                pass = scar.hit(hit.getDirection(), contact, damage, bullet.getDeltaMovement().length(), damage * powerPerDamage, resistance);
                if (pass) {
                    data.putDouble(SPENT, spent + Math.min(damage, resistance / powerPerDamage));
                    data.putLong(PASSED, key);
                }
            }
        }
        if (pass) Grid.trace(solid, holes, start, way, length, true, .92 + .52 * scale, bullet.getId());
        boolean destroyed = false;
        if (!scar.marks.isEmpty() || !holes.isEmpty()) {
            Recovery.track(chunk,scar);
            scars.entries.put(key,scar);
            chunk.setUnsaved(true);
            ScarUpdates.changed(level,key);
        }
        if (!continuation) {
            var entry = worldContact.subtract(way.scale(.04));
            var chips = new BlockParticleOption(ModHoles.CHIP.get(),state);
            for (int i=0; i<3; i++) {
                var velocity = Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(.1+level.random.nextDouble()*.05)
                    .add((level.random.nextDouble()-.5)*.1,.04+level.random.nextDouble()*.06,(level.random.nextDouble()-.5)*.1);
                level.sendParticles(chips,entry.x,entry.y,entry.z,0,velocity.x,velocity.y,velocity.z,1);
            }
        }
        if (pass && holes.cardinality() == solid.cardinality()) {
            destroyed = level.destroyBlock(pos,false);
            if (destroyed && level.getBlockState(pos) == state.getFluidState().createLegacyBlock()) {
                // setBlockState cleared the old scar. Only keep a restoration record for the empty space.
                var removed = new BlockScar();
                removed.removedState = net.minecraft.nbt.NbtUtils.writeBlockState(state);
                Recovery.track(chunk,removed);
                scars.entries.put(key,removed);
                chunk.setUnsaved(true);
            }
        }
        if (!continuation && effects != null) {
            var location = new BlockHitResult(worldContact,hit.getDirection(),pos,false);
            effects.play(pass, destroyed, bullet, location, state);
        }
        return pass;
    }

    private static double woundScale(EntityKineticBullet bullet) {
        if (bullet.getAmmoId() == null) return 1;
        return switch (bullet.getAmmoId().getPath()) {
            case "22wmr", "46x30", "57x28" -> .65f;
            case "9mm", "45acp", "762x25" -> .85f;
            case "545x39", "556x45", "58x42", "300blk", "762x39", "357mag" -> 1.10f;
            case "308", "30_06", "762x54", "792x57", "68x51fury", "45_70", "50ae", "500mag" -> 1.35f;
            case "338" -> 1.60f;
            case "50bmg" -> 1.90f;
            case "12g" -> .80f;
            default -> 1;
        };
    }
}
