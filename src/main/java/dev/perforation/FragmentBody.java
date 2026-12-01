package dev.perforation;

import java.util.ArrayList;
import java.util.BitSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;

public final class FragmentBody {
   public static final int TARGET_SIZE = 256;
   public final Vector3d center = new Vector3d();
   public final Vector3d position = new Vector3d();
   public final Vector3d previous = new Vector3d();
   public final Quaterniond rotation = new Quaterniond();
   public final Quaterniond previousRotation = new Quaterniond();
   private final Vector3d drift = new Vector3d();
   private final ArrayList<Vector3d> probes = new ArrayList<>();
   private final Vector3d scratch = new Vector3d();
   private final Vector3d axis = new Vector3d();
   private double fallSpeed;
   private double spin;
   private int still;

   public FragmentBody(BlockPos origin, BitSet part) {
      Vector3d[][] groups = new Vector3d[512][8];

      for (int i = part.nextSetBit(0); i >= 0; i = part.nextSetBit(i + 1)) {
         int x = i & 15;
         int y = i >> 4 & 15;
         int z = i >> 8;
         this.center.add((x + 0.5) / 16.0, (y + 0.5) / 16.0, (z + 0.5) / 16.0);

         for (int k = 0; k < 8; k++) {
            int dx = (k & 1) == 0 ? -1 : 1;
            int dy = (k & 2) == 0 ? -1 : 1;
            int dz = (k & 4) == 0 ? -1 : 1;
            if (!Grid.occupied(part, x + dx, y, z) || !Grid.occupied(part, x, y + dy, z) || !Grid.occupied(part, x, y, z + dz)) {
               int group = (x >> 1) + 8 * (y >> 1) + 64 * (z >> 1);
               Vector3d old = groups[group][k];
               double px = (x + 0.5 + 0.48 * dx) / 16.0;
               double py = (y + 0.5 + 0.48 * dy) / 16.0;
               double pz = (z + 0.5 + 0.48 * dz) / 16.0;
               if (old == null || px * dx + py * dy + pz * dz > old.x * dx + old.y * dy + old.z * dz) {
                  groups[group][k] = new Vector3d(px, py, pz);
               }
            }
         }
      }

      this.center.div(part.cardinality());

      for (Vector3d[] group : groups) {
         for (Vector3d point : group) {
            if (point != null) {
               this.probes.add(point.sub(this.center));
            }
         }
      }

      this.position.set(this.center).add(origin.getX(), origin.getY(), origin.getZ());
      this.previous.set(this.position);
   }

   private boolean blocked(FragmentBody.Collision world, Vector3d pos, Quaterniond rot) {
      for (Vector3d point : this.probes) {
         rot.transform(point, this.scratch).add(pos);
         if (world.solid(this.scratch.x, this.scratch.y, this.scratch.z)) {
            return true;
         }
      }

      return false;
   }

   public void push(Vec3 impulse, int cells) {
      double scale = Math.min(1.2, Math.sqrt(256.0 / Math.max(1, cells)));
      this.drift.add(impulse.x * scale, impulse.y * scale, impulse.z * scale);
      if (this.drift.lengthSquared() > 0.64) {
         this.drift.normalize(0.8);
      }

      this.still = 0;
   }

   public void step(FragmentBody.Collision world, long tick) {
      this.previous.set(this.position);
      this.previousRotation.set(this.rotation);
      if (this.still < 5 || tick % 10L == 0L || this.drift.lengthSquared() != 0.0) {
         if (this.drift.lengthSquared() > 0.0) {
            int substeps = Math.max(1, (int)Math.ceil(this.drift.length() / 0.04));
            Vector3d next = new Vector3d();

            for (int i = 0; i < substeps; i++) {
               for (int a = 0; a < 3; a++) {
                  double v = this.drift.get(a);
                  if (v != 0.0) {
                     next.set(this.position).setComponent(a, this.position.get(a) + v / substeps);
                     if (this.blocked(world, next, this.rotation)) {
                        this.drift.setComponent(a, 0.0);
                     } else {
                        this.position.set(next);
                     }
                  }
               }
            }

            this.drift.mul(this.fallSpeed == 0.0 ? 0.82 : 0.97);
            if (this.drift.lengthSquared() < 2.5E-5) {
               this.drift.zero();
            }
         }

         this.fallSpeed = Math.min(0.48, this.fallSpeed + 0.045);
         int steps = Math.max(1, (int)Math.ceil(this.fallSpeed / 0.045));
         double distance = this.fallSpeed / steps;
         Vector3d candidate = new Vector3d(this.position);

         for (int i = 0; i < steps; i++) {
            candidate.set(this.position).sub(0.0, distance, 0.0);
            if (this.blocked(world, candidate, this.rotation)) {
               double lo = 0.0;
               double hi = distance;

               for (int j = 0; j < 6; j++) {
                  double mid = (lo + hi) * 0.5;
                  candidate.set(this.position).sub(0.0, mid, 0.0);
                  if (this.blocked(world, candidate, this.rotation)) {
                     hi = mid;
                  } else {
                     lo = mid;
                  }
               }

               this.position.y -= lo;
               this.fallSpeed = 0.0;
               this.settle(world);
               return;
            }

            this.position.set(candidate);
         }

         this.still = 0;
         if (this.spin > 0.0) {
            Quaterniond tilted = new Quaterniond();
            tilted.setAngleAxis(this.spin, this.axis.x, this.axis.y, this.axis.z).mul(this.rotation);
            if (!this.blocked(world, this.position, tilted)) {
               this.rotation.set(tilted);
            }
         }
      }
   }

   private void settle(FragmentBody.Collision world) {
      double minX = Double.POSITIVE_INFINITY;
      double minZ = minX;
      double maxX = -minX;
      double maxZ = -minX;
      double contactY = this.position.y;

      for (Vector3d point : this.probes) {
         this.rotation.transform(point, this.scratch).add(this.position);
         if (world.solid(this.scratch.x, this.scratch.y - 0.003, this.scratch.z)) {
            minX = Math.min(minX, this.scratch.x);
            maxX = Math.max(maxX, this.scratch.x);
            minZ = Math.min(minZ, this.scratch.z);
            maxZ = Math.max(maxZ, this.scratch.z);
            contactY = Math.min(contactY, this.scratch.y);
         }
      }

      if (minX > maxX) {
         this.still = 0;
      } else {
         double px = net.minecraft.util.Mth.clamp(this.position.x, minX, maxX);
         double pz = net.minecraft.util.Mth.clamp(this.position.z, minZ, maxZ);
         double dx = this.position.x - px;
         double dz = this.position.z - pz;
         double lever = Math.hypot(dx, dz);
         if (lever < 0.008) {
            this.spin = 0.0;
            this.still++;
         } else {
            this.axis.set(dz / lever, 0.0, -dx / lever);
            this.spin = Math.min(0.13, this.spin + 0.22 * lever);
            Vector3d pivot = new Vector3d(px, contactY, pz);

            for (double angle = this.spin; angle > 0.001; angle *= 0.5) {
               Quaterniond delta = new Quaterniond().setAngleAxis(angle, this.axis.x, this.axis.y, this.axis.z);
               Vector3d pos = new Vector3d(this.position).sub(pivot).rotate(delta).add(pivot);
               Quaterniond rot = delta.mul(this.rotation, new Quaterniond());
               if (!this.blocked(world, pos, rot)) {
                  this.position.set(pos);
                  this.rotation.set(rot);
                  this.still = 0;
                  return;
               }
            }

            this.spin = 0.0;
            this.still++;
         }
      }
   }

   public interface Collision {
      boolean solid(double var1, double var3, double var5);
   }
}
