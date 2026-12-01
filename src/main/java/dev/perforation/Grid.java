package dev.perforation;

import java.util.BitSet;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class Grid {
   public static final int N = 16;

   public static int index(int x, int y, int z) {
      return x + 16 * y + 256 * z;
   }

   public static boolean inside(int n) {
      return n >= 0 && n < 16;
   }

   public static boolean reachesDropThreshold(BitSet solid, BitSet holes) {
      if (solid.isEmpty()) {
         return false;
      } else {
         BitSet removed = (BitSet)holes.clone();
         removed.and(solid);
         return removed.cardinality() * 3 >= solid.cardinality() * 2;
      }
   }

   public static boolean occupied(BitSet mask, int x, int y, int z) {
      return inside(x) && inside(y) && inside(z) && mask.get(index(x, y, z));
   }

   public static BitSet solid(VoxelShape shape) {
      BitSet cells = new BitSet(4096);

      for (AABB b : shape.toAabbs()) {
         for (int z = bound(b.minZ); z < bound(b.maxZ); z++) {
            for (int y = bound(b.minY); y < bound(b.maxY); y++) {
               cells.set(index(bound(b.minX), y, z), index(bound(b.maxX), y, z));
            }
         }
      }

      return cells;
   }

   private static int bound(double p) {
      return net.minecraft.util.Mth.clamp((int)((int)Math.ceil(p * 16.0 - 0.5)), 0, 16);
   }

   public static Grid.Path trace(BitSet solid, BitSet holes, Vec3 start, Vec3 dir, double length) {
      return walk(solid, holes, start, dir, length, false, 0.0, 0, Double.POSITIVE_INFINITY, false);
   }

   public static Grid.Path carve(
      BitSet solid, BitSet holes, Vec3 start, Vec3 dir, double length, double radius, int seed, double materialBudget, boolean opening
   ) {
      return walk(solid, holes, start, dir, length, true, radius, seed, materialBudget, opening);
   }

   private static Grid.Path walk(
      BitSet solid, BitSet holes, Vec3 start, Vec3 dir, double length, boolean carve, double radius, int seed, double materialBudget, boolean opening
   ) {
      double t = 0.0;
      double first = Double.POSITIVE_INFINITY;
      double thickness = 0.0;
      BitSet existing = carve ? (BitSet)holes.clone() : holes;

      while (t < length - 1.0E-8) {
         Vec3 q = start.add(dir.scale(t + 1.0E-7)).scale(16.0);
         int x = (int)Math.floor(q.x);
         int y = (int)Math.floor(q.y);
         int z = (int)Math.floor(q.z);
         if (inside(x) && inside(y) && inside(z)) {
            double step = Math.min(distance(q.x, dir.x), Math.min(distance(q.y, dir.y), distance(q.z, dir.z))) + 1.0E-7;
            double end = Math.min(length, t + step);
            if (solid.get(index(x, y, z)) && !existing.get(index(x, y, z))) {
               first = Math.min(first, t);
               double cost = carve ? step : end - t;
               if (thickness + cost > materialBudget + 1.0E-7 && (!opening || thickness != 0.0)) {
                  return new Grid.Path(first, thickness, true);
               }

               thickness += cost;
               if (carve) {
                  cutRing(solid, holes, x, y, z, start, dir, radius, seed);
               }
            }

            t = end;
            continue;
         }
         break;
      }

      return new Grid.Path(first, thickness, false);
   }

   private static double distance(double q, double d) {
      return Math.abs(d) < 1.0E-12 ? Double.POSITIVE_INFINITY : ((d > 0.0 ? Math.floor(q) + 1.0 : Math.floor(q)) - q) / (16.0 * d);
   }

   private static void cutRing(BitSet solid, BitSet holes, int x, int y, int z, Vec3 start, Vec3 dir, double radius, int seed) {
      holes.set(index(x, y, z));
      int axis = Math.abs(dir.x) >= Math.abs(dir.y) && Math.abs(dir.x) >= Math.abs(dir.z) ? 0 : (Math.abs(dir.y) >= Math.abs(dir.z) ? 1 : 2);

      for (int a = -2; a <= 2; a++) {
         for (int b = -2; b <= 2; b++) {
            int xx = x + (axis == 0 ? 0 : a);
            int yy = y + (axis == 0 ? a : (axis == 1 ? 0 : b));
            int zz = z + (axis == 2 ? 0 : b);
            if (occupied(solid, xx, yy, zz)) {
               int id = index(xx, yy, zz);
               Vec3 delta = new Vec3(xx + 0.5, yy + 0.5, zz + 0.5).subtract(start.scale(16.0));
               double edge = radius + ((Integer.rotateLeft(id * 73244475 ^ seed, 13) & 0xFF) / 255.0 - 0.5) * 0.48;
               if (!(delta.cross(dir).lengthSqr() > edge * edge) && (a == 0 && b == 0 || !onRay(xx, yy, zz, start, dir))) {
                  holes.set(id);
               }
            }
         }
      }
   }

   private static boolean onRay(int x, int y, int z, Vec3 start, Vec3 dir) {
      double entry = Double.NEGATIVE_INFINITY;
      double exit = Double.POSITIVE_INFINITY;

      for (int axis = 0; axis < 3; axis++) {
         double from = axis == 0 ? start.x : (axis == 1 ? start.y : start.z);
         double speed = axis == 0 ? dir.x : (axis == 1 ? dir.y : dir.z);
         int cell = axis == 0 ? x : (axis == 1 ? y : z);
         if (Math.abs(speed) < 1.0E-12) {
            if ((int)Math.floor(from * 16.0) != cell) {
               return false;
            }
         } else {
            double a = (cell / 16.0 - from) / speed;
            double b = ((cell + 1) / 16.0 - from) / speed;
            entry = Math.max(entry, Math.min(a, b));
            exit = Math.min(exit, Math.max(a, b));
         }
      }

      return exit - entry > 1.0E-8;
   }

   public record Path(double first, double thickness, boolean stopped) {
   }
}
