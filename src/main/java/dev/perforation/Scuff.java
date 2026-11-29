package dev.perforation;

import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;

/** Surface marks retain the face numbering and NBT keys of the original block saves. */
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
        double power = damage * Math.clamp(speed / 6, .5, 2.5);
        float radius = (float)Math.clamp(.06 + .008 * power, .06, .25);
        float depth = (float)Math.clamp(power / 8, .35, 1);
        for (int i = 0; i < marks.size(); i++) {
            Scuff old = marks.get(i);
            if (old.face == face && Math.abs(old.u - u) < .12f && Math.abs(old.v - v) < .12f) {
                marks.set(i, new Scuff(face, (old.u + u) / 2, (old.v + v) / 2,
                    Math.min(.25f, Math.max(old.r, radius) * 1.1f), Math.min(1, old.depth + depth * .6f)));
                return;
            }
        }
        if (marks.size() >= 24) marks.removeFirst();
        marks.add(new Scuff(face, u, v, radius, depth));
    }

    CompoundTag save() {
        var tag = new CompoundTag();
        tag.putByte("c", (byte)0);
        tag.putByte("f", (byte)face);
        tag.putFloat("u", u);
        tag.putFloat("w", v);
        tag.putFloat("r", r);
        tag.putFloat("d", depth);
        return tag;
    }

    static Scuff load(CompoundTag tag) {
        return new Scuff(Math.clamp(tag.getByte("f"), 0, 5), tag.getFloat("u"), tag.getFloat("w"),
            Math.clamp(tag.getFloat("r"), .01f, .3f), Math.clamp(tag.getFloat("d"), 0, 1));
    }
}
