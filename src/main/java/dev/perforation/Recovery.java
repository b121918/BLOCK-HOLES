package dev.perforation;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.Map.Entry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.event.level.ChunkEvent.Load;
import net.minecraftforge.event.level.ChunkEvent.Unload;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.TickEvent.LevelTickEvent;

@EventBusSubscriber(modid = "visceral_block_holes")
final class Recovery {
   private static final int DELAY = 600;
   private static final Map<ServerLevel, Set<LevelChunk>> active = new WeakHashMap<>();

   static boolean hasDamage(ServerLevel level) {
      Set<LevelChunk> chunks = active.get(level);
      return chunks != null && !chunks.isEmpty();
   }

   static void track(LevelChunk chunk, BlockScar scar) {
      ServerLevel level = (ServerLevel)chunk.getLevel();
      scar.recoverAt = (level.getGameTime() + 600L + 4L) / 5L * 5L;
      active.computeIfAbsent(level, key -> new HashSet<>()).add(chunk);
   }

   @SubscribeEvent
   static void load(Load event) {
      if (event.getLevel() instanceof ServerLevel level && event.getChunk() instanceof LevelChunk chunk && !Scars.get(chunk).entries.isEmpty()) {
         Map<Long, BlockScar> entries = Scars.get(chunk).entries;
         if (!entries.isEmpty()) {
            active.computeIfAbsent(level, key -> new HashSet<>()).add(chunk);

            for (BlockScar scar : entries.values()) {
               if (scar.recoverAt == 0L) {
                  scar.recoverAt = (level.getGameTime() + 600L + 4L) / 5L * 5L;
                  chunk.setUnsaved(true);
               }
            }
         }
      }
   }

   @SubscribeEvent
   static void unload(Unload event) {
      if (event.getLevel() instanceof ServerLevel level) {
         Set<LevelChunk> chunks = active.get(level);
         if (chunks != null) {
            chunks.remove(event.getChunk());
         }
      }
   }

   @SubscribeEvent
   static void leave(net.minecraftforge.event.level.LevelEvent.Unload event) {
      if (event.getLevel() instanceof ServerLevel level) {
         active.remove(level);
      }
   }

   @SubscribeEvent
   static void tick(LevelTickEvent event) {
      if (event.phase != TickEvent.Phase.END) return;
      if (event.level instanceof ServerLevel level && level.getGameTime() % 5L == 0L) {
         Set<LevelChunk> chunks = active.get(level);
         if (chunks != null && !chunks.isEmpty()) {
            for (LevelChunk chunk : new ArrayList<>(chunks)) {
               Map<Long, BlockScar> entries = Scars.get(chunk).entries;

               for (Entry<Long, BlockScar> entry : entries.entrySet()) {
                  BlockScar scar = entry.getValue();
                  if (scar.recoverAt > level.getGameTime()) {
                     long key = entry.getKey();
                     if (Fracture.recheck(level, BlockPos.of(key), scar)) {
                        chunk.setUnsaved(true);
                        ScarUpdates.changed(level, key);
                     }
                  }
               }

               for (long key : entries.entrySet()
                  .stream()
                  .filter(entryx -> ((BlockScar)entryx.getValue()).recoverAt <= level.getGameTime())
                  .map(Entry::getKey)
                  .toList()) {
                  BlockScar scar = entries.remove(key);
                  if (scar != null) {
                     BlockPos pos = BlockPos.of(key);
                     if (scar.removedState != null) {
                        BlockState original = NbtUtils.readBlockState(level.holderLookup(Registries.BLOCK), scar.removedState);
                        if (level.getBlockState(pos) == original.getFluidState().createLegacyBlock()) {
                           level.setBlockAndUpdate(pos, original);
                        }
                     }

                     ScarUpdates.changed(level, key);
                     chunk.setUnsaved(true);
                  }
               }

               if (entries.isEmpty()) {
                  chunks.remove(chunk);
               }
            }
         }
      }
   }
}
