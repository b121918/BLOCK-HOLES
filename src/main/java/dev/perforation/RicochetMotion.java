package dev.perforation;

import net.minecraft.world.phys.Vec3;
import net.minecraft.network.FriendlyByteBuf;

public record RicochetMotion(int entityId, Vec3 position, Vec3 velocity) {
   static void encode(RicochetMotion p, FriendlyByteBuf buf) {
      buf.writeVarInt(p.entityId);
      writeVector(buf, p.position);
      writeVector(buf, p.velocity);
   }

   static RicochetMotion decode(FriendlyByteBuf buf) {
      return new RicochetMotion(buf.readVarInt(), readVector(buf), readVector(buf));
   }

   static void writeVector(FriendlyByteBuf buf, Vec3 vector) {
      buf.writeDouble(vector.x);
      buf.writeDouble(vector.y);
      buf.writeDouble(vector.z);
   }

   static Vec3 readVector(FriendlyByteBuf buf) {
      return new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
   }
}
