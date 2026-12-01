package dev.perforation;

import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class Ricochet {
   private Ricochet() {
   }

   public static double chance(double hardness, double inwardCosine) {
      if (inwardCosine > 0.0 && inwardCosine < 0.71) {
         double limit = 30.0 + 15.0 * net.minecraft.util.Mth.clamp((hardness - 5.0) / 45.0, 0.0, 1.0);
         double angle = Math.toDegrees(Math.asin(inwardCosine));
         return 0.8 * Math.max(0.0, 1.0 - angle / limit);
      } else {
         return 0.0;
      }
   }

   static boolean hardSurface(BlockState state) {
      if (state.is(BlockTags.MINEABLE_WITH_SHOVEL)) {
         return false;
      } else {
         SoundType sound = state.getSoundType();
         return state.is(BlockTags.MINEABLE_WITH_PICKAXE) || sound == SoundType.STONE || sound == SoundType.METAL || sound == SoundType.NETHERITE_BLOCK;
      }
   }

   static Vec3 outgoing(Vec3 velocity, Vec3 normal, double scatter) {
      Vec3 tangent = velocity.subtract(normal.scale(velocity.dot(normal)));
      return tangent.add(normal.cross(tangent).scale(scatter)).subtract(normal.scale(velocity.dot(normal) * 0.7)).normalize().scale(velocity.length() * 0.65);
   }

   public interface Flight {
      boolean holes$hasBounced();

      void holes$prepareBounce(Vec3 var1, double var2);
   }
}
