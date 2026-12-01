package dev.perforation;

import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.event.level.LevelEvent.Unload;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.TickEvent.LevelTickEvent;

@EventBusSubscriber(modid = "visceral_block_holes")
final class ScarUpdates {
   private static final WeakHashMap<ServerLevel, LongOpenHashSet> pending = new WeakHashMap<>();

   static void changed(ServerLevel level, long pos) {
      pending.computeIfAbsent(level, unused -> new LongOpenHashSet()).add(pos);
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   static void flush(LevelTickEvent event) {
      if (event.phase != TickEvent.Phase.END) return;
      if (event.level instanceof ServerLevel level) {
         LongOpenHashSet positions = pending.remove(level);
         if (positions != null) {
            LongIterator it = positions.iterator();

            while (it.hasNext()) {
               long key = it.nextLong();
               BlockPos pos = BlockPos.of(key);
               LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
               if (chunk != null) {
                  BlockScar scar = !Scars.get(chunk).entries.isEmpty() ? Scars.get(chunk).entries.get(key) : null;
                  ScarPacket packet = scar == null ? ScarPacket.clear(pos) : ScarPacket.at(level, key, scar, true);
                  HolesNetwork.sendToChunk(chunk, packet);
               }
            }
         }
      }
   }

   @SubscribeEvent
   static void unload(Unload event) {
      if (event.getLevel() instanceof ServerLevel level) {
         pending.remove(level);
      }
   }
}
