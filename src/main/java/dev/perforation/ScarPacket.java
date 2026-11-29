package dev.perforation;

import java.util.*;
import dev.perforation.Scuff;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record ScarPacket(BlockPos pos, long[] mask, List<Scuff> marks) implements CustomPacketPayload {
    public static final Type<ScarPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ModHoles.ID, "scar"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScarPacket> CODEC = StreamCodec.of(
        (buf, p) -> {
            buf.writeBlockPos(p.pos);
            buf.writeLongArray(p.mask);
            buf.writeCollection(p.marks, (out,m) -> {
                out.writeByte(m.face());
                out.writeFloat(m.u()); out.writeFloat(m.v());
                out.writeFloat(m.r()); out.writeFloat(m.depth());
            });
        },
        buf -> new ScarPacket(buf.readBlockPos(), buf.readLongArray(null,64),
            buf.readCollection(net.minecraft.network.FriendlyByteBuf.limitValue(ArrayList::new,24),
                in -> new Scuff(in.readUnsignedByte(),in.readFloat(),in.readFloat(),in.readFloat(),in.readFloat())))
    );
    static ScarPacket at(long pos, BlockScar scar) {
        return new ScarPacket(BlockPos.of(pos), scar.holes.toLongArray(), List.copyOf(scar.marks));
    }
    static ScarPacket clear(BlockPos pos) {
        return new ScarPacket(pos,new long[0],List.of());
    }
    public Type<ScarPacket> type() { return TYPE; }
}
