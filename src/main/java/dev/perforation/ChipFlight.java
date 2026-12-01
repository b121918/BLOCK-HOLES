package dev.perforation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraft.network.FriendlyByteBuf;
import static dev.perforation.RicochetMotion.readVector;
import static dev.perforation.RicochetMotion.writeVector;

public record ChipFlight(BlockPos origin, long[] cells, Vec3 impulse) {
   static void encode(ChipFlight p, FriendlyByteBuf buf) {
      buf.writeBlockPos(p.origin);
      buf.writeLongArray(p.cells);
      writeVector(buf, p.impulse);
   }

   static ChipFlight decode(FriendlyByteBuf buf) {
      return new ChipFlight(buf.readBlockPos(), buf.readLongArray(null, 64), readVector(buf));
   }

}
