package dev.perforation;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class BlockScar {
   long recoverAt;
   CompoundTag removedState;
   final BitSet holes = new BitSet();
   final BitSet detached = new BitSet();
   Vec3 shotImpulse = Vec3.ZERO;
   long shotTick = Long.MIN_VALUE;
   int checkedHoleCount = -1;
   VoxelShape checkedShape;
   List<List<BitSet>> supportGroups = List.of();
   final ArrayList<Scuff> marks = new ArrayList<>();
   private VoxelShape originalShape;
   private VoxelShape carvedShape;
   private int carvedCount;
   private final Map<Integer, Double> panels = new HashMap<>();

   VoxelShape remainingShape(VoxelShape original) {
      int count = this.holes.cardinality();
      if (original == this.originalShape && count == this.carvedCount) {
         return this.carvedShape;
      } else {
         VoxelShape remaining = original;
         int first = this.holes.nextSetBit(0);

         while (first >= 0) {
            int x = first & 15;
            int y = first >> 4 & 15;
            int z = first >> 8;
            int end = Math.min(this.holes.nextClearBit(first), first + 16 - x);
            VoxelShape cut = Shapes.box(x / 16.0, y / 16.0, z / 16.0, (x + end - first) / 16.0, (y + 1) / 16.0, (z + 1) / 16.0);
            remaining = Shapes.joinUnoptimized(remaining, cut, BooleanOp.ONLY_FIRST);
            first = this.holes.nextSetBit(end);
         }

         this.originalShape = original;
         this.carvedCount = count;
         this.carvedShape = remaining.optimize();
         return this.carvedShape;
      }
   }

   void graze(Direction side, Vec3 contact, Vec3 tangent, double damage) {
      this.hit(side, contact, Math.min(5.0, damage), 3.0, 0.0, 0.0);
      Vec3 end = contact.add(tangent.scale(0.1));
      if (end.x >= 0.0 && end.x <= 1.0 && end.y >= 0.0 && end.y <= 1.0 && end.z >= 0.0 && end.z <= 1.0) {
         this.hit(side, end, Math.min(3.0, damage), 3.0, 0.0, 0.0);
      }
   }

   boolean hit(Direction side, Vec3 point, double damage, double speed, double force, double resistance) {
      int face = Scuff.face(side);
      float u = (float)(2.0 * (side.getAxis() == Axis.X ? point.y : point.x) - 1.0);
      float v = (float)(2.0 * (side.getAxis() == Axis.Z ? point.y : point.z) - 1.0);
      Scuff.add(this.marks, face, u, v, damage, speed);
      int key = 16 * face + 4 * patch(v) + patch(u);
      if (!(force > 0.0)) {
         return false;
      } else {
         double absorbed = Math.min(force, resistance);
         double gain = force - absorbed;
         if (resistance > 0.0) {
            gain += 0.5 * absorbed * (absorbed / resistance);
         }

         double total = this.panels.getOrDefault(key, 0.0) + gain;
         double limit = 0.55 * resistance;
         if (!(force > resistance) && !(total >= limit) && !(limit - total <= 4.0 * Math.ulp(limit))) {
            this.panels.put(key, total);
            return false;
         } else {
            this.panels.remove(key);
            return true;
         }
      }
   }

   private static int patch(float coordinate) {
      return net.minecraft.util.Mth.clamp((int)((int)((coordinate + 1.0F) * 2.0F)), 0, 3);
   }

   CompoundTag save() {
      CompoundTag tag = new CompoundTag();
      tag.putLong("recoverAt", this.recoverAt);
      if (this.removedState != null) {
         tag.put("removedState", this.removedState);
      }

      tag.putLongArray("holes", this.holes.toLongArray());
      if (!this.detached.isEmpty()) {
         tag.putLongArray("detached", this.detached.toLongArray());
      }

      CompoundTag surface = new CompoundTag();
      surface.putInt("v", 5);
      ListTag list = new ListTag();

      for (Scuff mark : this.marks) {
         list.add(mark.save());
      }

      surface.put("marks", list);
      tag.put("surface", surface);
      CompoundTag pressure = new CompoundTag();
      this.panels.forEach((key, value) -> {
         CompoundTag panel = new CompoundTag();
         panel.putInt("v", 5);
         ListTag values = new ListTag();
         values.add(DoubleTag.valueOf(value));
         panel.put("pressure", values);
         pressure.put(key.toString(), panel);
      });
      tag.put("panels", pressure);
      return tag;
   }

   static BlockScar load(CompoundTag parent, String key) {
      CompoundTag saved = parent.getCompound(key);
      boolean legacy = parent.contains(key, 12);
      long[] mask = legacy ? parent.getLongArray(key) : saved.getLongArray("holes");
      BlockScar scar = new BlockScar();
      if (mask.length <= 64) {
         scar.holes.or(BitSet.valueOf(mask));
      }

      long[] detached = saved.getLongArray("detached");
      if (detached.length <= 64) {
         scar.detached.or(BitSet.valueOf(detached));
         scar.detached.and(scar.holes);
      }

      ListTag marks = saved.getCompound("surface").getList("marks", 10);

      for (int i = 0; i < marks.size() && scar.marks.size() < 24; i++) {
         CompoundTag mark = marks.getCompound(i);
         if (mark.getByte("c") == 0) {
            scar.marks.add(Scuff.load(mark));
         }
      }

      scar.recoverAt = saved.getLong("recoverAt");
      if (saved.contains("removedState", 10)) {
         scar.removedState = saved.getCompound("removedState");
      }

      CompoundTag panels = saved.getCompound("panels");

      for (String panel : panels.getAllKeys()) {
         int index = Integer.parseInt(panel);
         if (index >= 0 && index < 96) {
            CompoundTag state = panels.getCompound(panel);
            double value = state.getList("pressure", 6).getDouble(0);
            if (state.getInt("v") < 4) {
               int[] old = state.getIntArray("pressure");
               value = old.length == 1 ? old[0] / 100.0 : 0.0;
            }

            if (Double.isFinite(value) && value > 0.0) {
               scar.panels.put(index, value);
            }
         }
      }

      return scar;
   }
}
