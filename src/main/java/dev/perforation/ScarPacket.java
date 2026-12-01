package dev.perforation;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public record ScarPacket(BlockPos pos, long[] mask, List<Scuff> marks, long[] detached, long recoverAt, int stateId, boolean removed, boolean animate) {
   static void encode(ScarPacket p, FriendlyByteBuf buf) {
         buf.writeBlockPos(p.pos);
         buf.writeLongArray(p.mask);
         buf.writeLongArray(p.detached);
         buf.writeVarLong(p.recoverAt);
         buf.writeVarInt(p.stateId);
         buf.writeBoolean(p.removed);
         buf.writeBoolean(p.animate);
         buf.writeCollection(p.marks, (out, m) -> {
            out.writeByte(m.face());
            out.writeFloat(m.u());
            out.writeFloat(m.v());
            out.writeFloat(m.r());
            out.writeFloat(m.depth());
         });
   }

   static ScarPacket decode(FriendlyByteBuf buf) {
         BlockPos pos = buf.readBlockPos();
         long[] mask = buf.readLongArray(null, 64);
         long[] detached = buf.readLongArray(null, 64);
         long until = buf.readVarLong();
         int state = buf.readVarInt();
         boolean removed = buf.readBoolean();
         boolean animate = buf.readBoolean();
         ArrayList<Scuff> marks = (ArrayList<Scuff>)buf.readCollection(
            FriendlyByteBuf.limitValue(ArrayList::new, 24),
            in -> new Scuff(in.readUnsignedByte(), in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat())
         );
         return new ScarPacket(pos, mask, marks, detached, until, state, removed, animate);
   }

   public ScarPacket(BlockPos pos, long[] mask, List<Scuff> marks) {
      this(pos, mask, marks, new long[0], 0L, 0, false, false);
   }

   static ScarPacket at(ServerLevel level, long key, BlockScar scar, boolean animate) {
      BlockPos pos = BlockPos.of(key);
      BlockState state = scar.removedState == null
         ? level.getBlockState(pos)
         : NbtUtils.readBlockState(level.holderLookup(Registries.BLOCK), scar.removedState);
      return new ScarPacket(
         pos,
         scar.holes.toLongArray(),
         List.copyOf(scar.marks),
         scar.detached.toLongArray(),
         scar.recoverAt,
         Block.getId(state),
         scar.removedState != null,
         animate
      );
   }

   static ScarPacket clear(BlockPos pos) {
      return new ScarPacket(pos, new long[0], List.of());
   }

}
