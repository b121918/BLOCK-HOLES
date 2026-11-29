package dev.perforation;

import java.util.*;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class Grid {
    public static final int N = 16;
    public static int index(int x, int y, int z) { return x + N*y + N*N*z; }
    public static boolean inside(int n) { return n >= 0 && n < N; }
    public static boolean occupied(BitSet mask, int x, int y, int z) {
        return inside(x) && inside(y) && inside(z) && mask.get(index(x,y,z));
    }
    public static BitSet solid(VoxelShape shape) {
        BitSet cells = new BitSet(N*N*N);
        for (AABB b : shape.toAabbs()) {
            for (int z = bound(b.minZ); z < bound(b.maxZ); z++)
                for (int y = bound(b.minY); y < bound(b.maxY); y++)
                    cells.set(index(bound(b.minX),y,z), index(bound(b.maxX),y,z));
        }
        return cells;
    }
    private static int bound(double p) { return Math.clamp((int)Math.ceil(p*N - 0.5), 0, N); }

    public record Path(double first, double thickness) {}

    // Trace the entire block to price the remaining material once, even across game ticks.
    // With carve enabled, restrict the cut to the segment the projectile actually travelled.
    public static Path trace(BitSet solid, BitSet holes, Vec3 start, Vec3 dir, double length, boolean carve, double radius, int seed) {
        double t = 0, first = Double.POSITIVE_INFINITY, thickness = 0;
        BitSet existing = carve ? (BitSet) holes.clone() : holes;
        while (t < length - 1e-8) {
            Vec3 q = start.add(dir.scale(t + 1e-7)).scale(N);
            int x = (int)Math.floor(q.x), y = (int)Math.floor(q.y), z = (int)Math.floor(q.z);
            if (!inside(x) || !inside(y) || !inside(z)) break;
            double step = Math.min(distance(q.x,dir.x), Math.min(distance(q.y,dir.y),distance(q.z,dir.z))) + 1e-7;
            double end = Math.min(length, t + step);
            if (solid.get(index(x,y,z)) && !existing.get(index(x,y,z))) {
                first = Math.min(first, t);
                thickness += end - t;
                if (carve) cutRing(solid, holes, x,y,z, start, dir, radius, seed);
            }
            t = end;
        }
        return new Path(first, thickness);
    }
    private static double distance(double q, double d) {
        if (Math.abs(d) < 1e-12) return Double.POSITIVE_INFINITY;
        return ((d > 0 ? Math.floor(q)+1 : Math.floor(q)) - q) / (N*d);
    }
    private static void cutRing(BitSet solid, BitSet holes, int x,int y,int z, Vec3 start,Vec3 dir,double radius,int seed) {
        holes.set(index(x,y,z));
        // Widen the current transverse slice only, so widening cannot pre-drill the next layer.
        int axis = Math.abs(dir.x) >= Math.abs(dir.y) && Math.abs(dir.x) >= Math.abs(dir.z) ? 0 : Math.abs(dir.y) >= Math.abs(dir.z) ? 1 : 2;
        for(int a=-2;a<=2;a++) for(int b=-2;b<=2;b++) {
            int xx=x+(axis==0?0:a), yy=y+(axis==0?a:axis==1?0:b), zz=z+(axis==2?0:b);
            if (!occupied(solid,xx,yy,zz)) continue;
            int id=index(xx,yy,zz);
            Vec3 delta = new Vec3(xx+.5,yy+.5,zz+.5).subtract(start.scale(N));
            double edge = radius + ((Integer.rotateLeft(id*0x45d9f3b ^ seed,13)&255)/255.0-.5)*.48;
            if(delta.cross(dir).lengthSqr() <= edge*edge) holes.set(id);
        }
    }
}
