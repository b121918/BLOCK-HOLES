package dev.perforation.client;

import dev.perforation.*;
import dev.perforation.Scuff;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.*;

@EventBusSubscriber(modid=ModHoles.ID,value=Dist.CLIENT)
public final class ClientScars {
    record Surface(BitSet holes, List<Scuff> marks, int seed) {}
    private static final Map<Long, Map<Long,Surface>> chunks = new ConcurrentHashMap<>();
    // Written by the client thread, read by chunk mesh workers.
    private static final Map<Long,Integer> sectionCounts = new ConcurrentHashMap<>();
    private static final Direction[] FACES = Direction.values();

    static boolean affectsSection(BlockPos pos) {
        return !sectionCounts.isEmpty() && sectionCounts.containsKey(SectionPos.asLong(pos));
    }

    private static void countSections(BlockPos pos, int delta) {
        long center = SectionPos.asLong(pos);
        countSection(center,delta);
        for (Direction face : FACES) {
            long adjacent = SectionPos.asLong(pos.relative(face));
            if (adjacent != center) countSection(adjacent,delta);
        }
    }

    private static void countSection(long section, int delta) {
        sectionCounts.compute(section, (key, old) -> {
            int count = (old == null ? 0 : old) + delta;
            return count == 0 ? null : count;
        });
    }
    static Surface get(BlockPos pos) {
        var entries = chunks.get(ChunkPos.asLong(pos));
        return entries == null ? null : entries.get(pos.asLong());
    }
    public static void receive(ScarPacket packet) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        var pos = packet.pos();
        var key = ChunkPos.asLong(pos);
        if (packet.mask().length == 0 && packet.marks().isEmpty()) {
            var entries=chunks.get(key);
            if (entries!=null) {
                if (entries.remove(pos.asLong()) != null) countSections(pos,-1);
                if (entries.isEmpty()) chunks.remove(key);
            }
        } else {
            var surface=new Surface(BitSet.valueOf(packet.mask()),List.copyOf(packet.marks()),pos.hashCode());
            var old = chunks.computeIfAbsent(key, unused -> new ConcurrentHashMap<>()).put(pos.asLong(),surface);
            if (old == null) countSections(pos,1);
        }
        mc.levelRenderer.setBlocksDirty(pos.getX()-1,pos.getY()-1,pos.getZ()-1,pos.getX()+1,pos.getY()+1,pos.getZ()+1);
    }
    @SubscribeEvent static void unload(ChunkEvent.Unload e) {
        if (!e.getLevel().isClientSide()) return;
        var entries = chunks.remove(e.getChunk().getPos().toLong());
        if (entries != null) entries.keySet().forEach(key -> countSections(BlockPos.of(key),-1));
    }
    @SubscribeEvent static void leave(LevelEvent.Unload e) {
        if (e.getLevel().isClientSide()) {
            chunks.clear();
            sectionCounts.clear();
        }
    }
}
