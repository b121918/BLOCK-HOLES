package dev.perforation;

import com.tacz.guns.entity.EntityKineticBullet;
import dev.perforation.mixin.BulletAccess;
import java.util.BitSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class Impacts {
   private static final String SPENT = "visceral_block_holes:spent";
   private static final String PASSED = "visceral_block_holes:passed";

   public static void restartAfterBounce(EntityKineticBullet bullet) {
      bullet.getPersistentData().remove("visceral_block_holes:spent");
      bullet.getPersistentData().remove("visceral_block_holes:passed");
   }

   public static Boolean hit(EntityKineticBullet bullet, ClipContext ray, BlockHitResult hit, BlockState state, Impacts.Effects effects) {
      if (bullet.level() instanceof ServerLevel level && !((BulletAccess)bullet).holes$isExplosive()) {
         BlockPos pos = hit.getBlockPos();
         float hardness = state.getDestroySpeed(level, pos);
         if (!(hardness < 0.0F) && !state.hasBlockEntity() && state.getRenderShape() == RenderShape.MODEL && level.getWorldBorder().isWithinBounds(pos)) {
            VoxelShape shape = state.getCollisionShape(level, pos);
            if (shape.isEmpty()) {
               return null;
            } else {
               Entity owner = bullet.getOwner();
               if (!(owner instanceof Player player && (!player.mayBuild() || !level.mayInteract(player, pos)))) {
                  Vec3 way = ray.getTo().subtract(ray.getFrom()).normalize();
                  if (way.lengthSqr() < 0.5) {
                     return null;
                  } else {
                     LevelChunk chunk = level.getChunkAt(pos);
                     long key = pos.asLong();
                     Scars scars = Scars.get(chunk);
                     BlockScar scar = scars.entries.get(key);
                     if (scar != null && scar.recoverAt > 0L && scar.recoverAt <= level.getGameTime()) {
                        Scars.clear(chunk, pos);
                        scar = null;
                     }

                     if (scar == null) {
                        scar = new BlockScar();
                     }

                     BitSet holes = scar.holes;
                     BitSet solid = Grid.solid(shape);
                     Vec3 start = hit.getLocation().subtract(Vec3.atLowerCornerOf(pos));
                     double length = hit.getLocation().distanceTo(ray.getTo());
                     Grid.Path path = Grid.trace(solid, holes, start, way, 2.0);
                     if (path.first() >= length) {
                        return true;
                     } else {
                        CompoundTag data = bullet.getPersistentData();
                        boolean continuation = data.contains("visceral_block_holes:passed") && data.getLong("visceral_block_holes:passed") == key;
                        boolean pass = false;
                        Vec3 contact = start.add(way.scale(path.first()));
                        Vec3 worldContact = contact.add(Vec3.atLowerCornerOf(pos));
                        double impactDamage = bullet.getDamage(worldContact);
                        if (Double.isFinite(impactDamage) && Float.isFinite(hardness)) {
                           double spent = data.getDouble("visceral_block_holes:spent");
                           double damage = Math.max(0.0, impactDamage - spent);
                           double strength = net.minecraft.util.Mth.clamp((impactDamage - 7.0) / 68.0, 0.0, 1.0);
                           double powerPerDamage = 1.28 * (0.85 + 1.05 * strength);
                           double power = damage * powerPerDamage;
                           double unitCost = 12.0F + 10.0F * hardness;
                           boolean bounced = false;
                           Ricochet.Flight flight = (Ricochet.Flight)bullet;
                           if (damage > 0.0 && !continuation && !flight.holes$hasBounced() && path.first() == 0.0 && !hit.isInside()) {
                              Vec3 normal = Vec3.atLowerCornerOf(hit.getDirection().getNormal());
                              double chance = Ricochet.chance(hardness, -way.dot(normal));
                              if (chance > 0.0 && Ricochet.hardSurface(state) && bullet.getRandom().nextDouble() < chance) {
                                 Vec3 tangent = way.subtract(normal.scale(way.dot(normal))).normalize();
                                 scar.graze(hit.getDirection(), contact, tangent, damage);
                                 flight.holes$prepareBounce(
                                    Ricochet.outgoing(bullet.getDeltaMovement(), normal, (bullet.getRandom().nextDouble() - 0.5) * 0.08), spent
                                 );
                                 bounced = true;
                              }
                           }

                           boolean opened = damage > 0.0
                              && !bounced
                              && (
                                 continuation
                                    || scar.hit(hit.getDirection(), contact, damage, bullet.getDeltaMovement().length(), power, unitCost * path.thickness())
                              );
                           if (opened) {
                              scar.shotImpulse = way.scale(net.minecraft.util.Mth.clamp(0.15 + 0.006 * impactDamage, 0.15, 0.65));
                              scar.shotTick = level.getGameTime();
                              BitSet before = (BitSet)holes.clone();
                              Grid.Path cut = Grid.carve(
                                 solid, holes, start, way, length, 0.92 + 0.52 * holeWidthScale(bullet), bullet.getId(), power / unitCost, !continuation
                              );
                              pass = !cut.stopped();
                              data.putDouble("visceral_block_holes:spent", spent + Math.min(damage, cut.thickness() * unitCost / powerPerDamage));
                              if (pass) {
                                 data.putLong("visceral_block_holes:passed", key);
                              }

                              Fracture.detach(level, pos, solid, before, scar);
                           }

                           boolean destroyed = false;
                           if (!scar.marks.isEmpty() || !holes.isEmpty()) {
                              Recovery.track(chunk, scar);
                              scars.entries.put(key, scar);
                              chunk.setUnsaved(true);
                              ScarUpdates.changed(level, key);
                           }

                           if (!continuation) {
                              Vec3 entry = worldContact.subtract(way.scale(0.04));
                              BlockParticleOption chips = new BlockParticleOption(ModHoles.CHIP.get(), state);

                              for (int i = 0; i < 3; i++) {
                                 Vec3 velocity = Vec3.atLowerCornerOf(hit.getDirection().getNormal())
                                    .scale(0.1 + level.random.nextDouble() * 0.05)
                                    .add(
                                       (level.random.nextDouble() - 0.5) * 0.1,
                                       0.04 + level.random.nextDouble() * 0.06,
                                       (level.random.nextDouble() - 0.5) * 0.1
                                    );
                                 level.sendParticles(chips, entry.x, entry.y, entry.z, 0, velocity.x, velocity.y, velocity.z, 1.0);
                              }
                           }

                           if (opened && Grid.reachesDropThreshold(solid, holes)) {
                              destroyed = level.destroyBlock(pos, true, owner);
                           }

                           if (!continuation && effects != null) {
                              BlockHitResult location = new BlockHitResult(worldContact, hit.getDirection(), pos, false);
                              effects.play(pass, destroyed, bullet, location, state);
                           }

                           return pass;
                        } else {
                           return null;
                        }
                     }
                  }
               } else {
                  return null;
               }
            }
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   private static double holeWidthScale(EntityKineticBullet bullet) {
      if (bullet.getAmmoId() == null) {
         return 1.0;
      } else {
         String var1 = bullet.getAmmoId().getPath();

         return switch (var1) {
            case "22wmr", "46x30", "57x28" -> 0.65F;
            case "9mm", "45acp", "762x25" -> 0.85F;
            case "545x39", "556x45", "58x42", "300blk", "762x39", "357mag" -> 1.1F;
            case "308", "30_06", "762x54", "792x57", "68x51fury", "45_70", "50ae", "500mag" -> 1.35F;
            case "338" -> 1.6F;
            case "50bmg" -> 1.9F;
            case "12g" -> 0.8F;
            default -> 1.0;
         };
      }
   }

   @FunctionalInterface
   public interface Effects {
      void play(boolean var1, boolean var2, EntityKineticBullet var3, BlockHitResult var4, BlockState var5);
   }
}
