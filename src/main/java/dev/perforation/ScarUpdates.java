package dev.perforation;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid=ModHoles.ID)
final class ScarUpdates {
    private static final WeakHashMap<ServerLevel, LongOpenHashSet> pending = new WeakHashMap<>();

    static void changed(ServerLevel level, long pos) {
        pending.computeIfAbsent(level, unused -> new LongOpenHashSet()).add(pos);
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    static void flush(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var positions = pending.remove(level);
        if (positions == null) return;
        var it = positions.iterator();
        while (it.hasNext()) {
            long key = it.nextLong();
            BlockPos pos = BlockPos.of(key);
            var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            if (chunk == null) continue;
            var scar = chunk.hasData(ModHoles.SCARS) ? chunk.getData(ModHoles.SCARS).entries.get(key) : null;
            var packet = scar == null || scar.removedState != null
                ? ScarPacket.clear(pos) : ScarPacket.at(key, scar);
            PacketDistributor.sendToPlayersTrackingChunk(level, chunk.getPos(), packet);
        }
    }

    @SubscribeEvent static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) pending.remove(level);
    }
}
