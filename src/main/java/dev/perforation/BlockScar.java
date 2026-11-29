package dev.perforation;

import java.util.ArrayList;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.DoubleTag;
import java.util.BitSet;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class BlockScar {
    long recoverAt;
    CompoundTag removedState;
    final BitSet holes = new BitSet();
    final ArrayList<Scuff> marks = new ArrayList<>();
    private VoxelShape originalShape, carvedShape;
    private int carvedCount;

    VoxelShape remainingShape(VoxelShape original) {
        // Holes only grow during the lifetime of a scar.
        int count = holes.cardinality();
        if (original == originalShape && count == carvedCount) return carvedShape;
        VoxelShape remaining = original;
        for (int first = holes.nextSetBit(0); first >= 0;) {
            int x = first & 15, y = first >> 4 & 15, z = first >> 8;
            int end = Math.min(holes.nextClearBit(first), first + Grid.N - x);
            VoxelShape cut = Shapes.box(x/16d,y/16d,z/16d,(x+end-first)/16d,(y+1)/16d,(z+1)/16d);
            remaining = Shapes.joinUnoptimized(remaining,cut,BooleanOp.ONLY_FIRST);
            first = holes.nextSetBit(end);
        }
        originalShape = original;
        carvedCount = count;
        carvedShape = remaining.optimize();
        return carvedShape;
    }
    private final Map<Integer, Double> panels = new HashMap<>();

    boolean hit(Direction side, Vec3 point, double damage, double speed, double force, double resistance) {
        int face = Scuff.face(side);
        float u = (float)(2 * (side.getAxis() == Direction.Axis.X ? point.y : point.x) - 1);
        float v = (float)(2 * (side.getAxis() == Direction.Axis.Z ? point.y : point.z) - 1);
        Scuff.add(marks, face, u, v, damage, speed);
        int key = 16 * face + 4 * patch(v) + patch(u);
        if (!(force > 0)) return false;
        double absorbed = Math.min(force, resistance);
        double gain = force - absorbed;
        if (resistance > 0) gain += .5 * absorbed * (absorbed / resistance);
        double total = panels.getOrDefault(key, 0d) + gain;
        double limit = .55 * resistance;
        if (force > resistance || total >= limit || limit - total <= 4 * Math.ulp(limit)) {
            panels.remove(key);
            return true;
        }
        panels.put(key, total);
        return false;
    }

    private static int patch(float coordinate) {
        return Math.clamp((int)((coordinate + 1)*2), 0, 3);
    }

    CompoundTag save() {
        var tag = new CompoundTag();
        tag.putLong("recoverAt", recoverAt);
        if (removedState != null) tag.put("removedState", removedState);
        tag.putLongArray("holes", holes.toLongArray());
        var surface = new CompoundTag();
        surface.putInt("v", 5);
        var list = new ListTag();
        for (var mark : marks) list.add(mark.save());
        surface.put("marks", list);
        tag.put("surface", surface);
        var pressure = new CompoundTag();
        panels.forEach((key, value) -> {
            var panel = new CompoundTag();
            panel.putInt("v", 5);
            var values = new ListTag();
            values.add(DoubleTag.valueOf(value));
            panel.put("pressure", values);
            pressure.put(key.toString(), panel);
        });
        tag.put("panels", pressure);
        return tag;
    }

    static BlockScar load(CompoundTag parent, String key) {
        var saved = parent.getCompound(key);
        boolean legacy = parent.contains(key, Tag.TAG_LONG_ARRAY);
        long[] mask = legacy ? parent.getLongArray(key) : saved.getLongArray("holes");
        var scar = new BlockScar();
        if (mask.length <= 64) scar.holes.or(BitSet.valueOf(mask));
        var marks = saved.getCompound("surface").getList("marks", Tag.TAG_COMPOUND);
        for (int i = 0; i < marks.size() && scar.marks.size() < 24; i++) {
            var mark = marks.getCompound(i);
            if (mark.getByte("c") == 0) scar.marks.add(Scuff.load(mark));
        }
        scar.recoverAt = saved.getLong("recoverAt");
        if (saved.contains("removedState", Tag.TAG_COMPOUND)) scar.removedState = saved.getCompound("removedState");
        var panels = saved.getCompound("panels");
        for (String panel : panels.getAllKeys()) {
            int index = Integer.parseInt(panel);
            if (index < 0 || index >= 96) continue;
            var state = panels.getCompound(panel);
            double value = state.getList("pressure", Tag.TAG_DOUBLE).getDouble(0);
            if (state.getInt("v") < 4) {
                int[] old = state.getIntArray("pressure");
                value = old.length == 1 ? old[0] / 100d : 0;
            }
            if (Double.isFinite(value) && value > 0) scar.panels.put(index, value);
        }
        return scar;
    }
}
