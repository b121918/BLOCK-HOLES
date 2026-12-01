package dev.perforation;

import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;

public record Scuff(int face, float u, float v, float r, float depth) {
   public static int face(Direction direction) {
      return switch (direction) {
         case WEST -> 0;
         case EAST -> 1;
         case DOWN -> 2;
         case UP -> 3;
         case NORTH -> 4;
         case SOUTH -> 5;
      };
   }

   static void add(List<Scuff> marks, int face, float u, float v, double damage, double speed) {
      double power = damage * net.minecraft.util.Mth.clamp(speed / 6.0, 0.5, 2.5);
      float radius = (float)net.minecraft.util.Mth.clamp(0.06 + 0.008 * power, 0.06, 0.25);
      float depth = (float)net.minecraft.util.Mth.clamp(power / 8.0, 0.35, 1.0);

      for (int i = 0; i < marks.size(); i++) {
         Scuff old = marks.get(i);
         if (old.face == face && Math.abs(old.u - u) < 0.12F && Math.abs(old.v - v) < 0.12F) {
            marks.set(
               i,
               new Scuff(
                  face, (old.u + u) / 2.0F, (old.v + v) / 2.0F, Math.min(0.25F, Math.max(old.r, radius) * 1.1F), Math.min(1.0F, old.depth + depth * 0.6F)
               )
            );
            return;
         }
      }

      if (marks.size() >= 24) {
         marks.remove(0);
      }

      marks.add(new Scuff(face, u, v, radius, depth));
   }

   CompoundTag save() {
      CompoundTag tag = new CompoundTag();
      tag.putByte("c", (byte)0);
      tag.putByte("f", (byte)this.face);
      tag.putFloat("u", this.u);
      tag.putFloat("w", this.v);
      tag.putFloat("r", this.r);
      tag.putFloat("d", this.depth);
      return tag;
   }

   static Scuff load(CompoundTag tag) {
      return new Scuff(
         net.minecraft.util.Mth.clamp((int)tag.getByte("f"), 0, 5),
         tag.getFloat("u"),
         tag.getFloat("w"),
         net.minecraft.util.Mth.clamp(tag.getFloat("r"), 0.01F, 0.3F),
         net.minecraft.util.Mth.clamp(tag.getFloat("d"), 0.0F, 1.0F)
      );
   }
}
