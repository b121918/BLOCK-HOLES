package dev.perforation.client;

import dev.perforation.ScarPacket;
import dev.perforation.Scuff;
import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.event.level.ChunkEvent.Unload;

@EventBusSubscriber(modid = "visceral_block_holes", value = Dist.CLIENT)
public final class ClientScars {
   public static void ricochet(dev.perforation.RicochetMotion packet) {
      var level = Minecraft.getInstance().level;
      if (level == null) return;
      var bullet = level.getEntity(packet.entityId());
      if (bullet instanceof dev.perforation.Ricochet.Flight) {
         bullet.setPos(packet.position());
         bullet.setDeltaMovement(packet.velocity());
      }
   }

   private static final Map<Long, Map<Long, ClientScars.Surface>> chunks = new ConcurrentHashMap<>();
   private static final Map<Long, Integer> sectionCounts = new ConcurrentHashMap<>();
   private static final Direction[] FACES = Direction.values();

   static boolean affectsSection(BlockPos pos) {
      return !sectionCounts.isEmpty() && sectionCounts.containsKey(SectionPos.asLong(pos));
   }

   private static void countSections(BlockPos pos, int delta) {
      long center = SectionPos.asLong(pos);
      countSection(center, delta);

      for (Direction face : FACES) {
         long adjacent = SectionPos.asLong(pos.relative(face));
         if (adjacent != center) {
            countSection(adjacent, delta);
         }
      }
   }

   private static void countSection(long section, int delta) {
      sectionCounts.compute(section, (key, old) -> {
         int count = (old == null ? 0 : old) + delta;
         return count == 0 ? null : count;
      });
   }

   static ClientScars.Surface get(BlockPos pos) {
      Map<Long, ClientScars.Surface> entries = chunks.get(ChunkPos.asLong(pos));
      return entries == null ? null : entries.get(pos.asLong());
   }

   public static void receive(ScarPacket packet) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null) {
         BlockPos pos = packet.pos();
         long key = ChunkPos.asLong(pos);
         if (packet.recoverAt() > 0L) {
            Fragments.update(mc.level, packet);
            if (!packet.removed()) {
               return;
            }
         } else {
            Fragments.clear(pos);
         }

         if (packet.removed() || packet.mask().length == 0 && packet.marks().isEmpty()) {
            Map<Long, ClientScars.Surface> entries = chunks.get(key);
            if (entries != null) {
               if (entries.remove(pos.asLong()) != null) {
                  countSections(pos, -1);
               }

               if (entries.isEmpty()) {
                  chunks.remove(key);
               }
            }

            mc.levelRenderer.setBlocksDirty(pos.getX() - 1, pos.getY() - 1, pos.getZ() - 1, pos.getX() + 1, pos.getY() + 1, pos.getZ() + 1);
         } else {
            ClientScars.Surface surface = new ClientScars.Surface(BitSet.valueOf(packet.mask()), List.copyOf(packet.marks()), pos.hashCode());
            show(pos, surface);
         }
      }
   }

   static void show(BlockPos pos, ClientScars.Surface surface) {
      ClientScars.Surface old = chunks.computeIfAbsent(ChunkPos.asLong(pos), unused -> new ConcurrentHashMap<>()).put(pos.asLong(), surface);
      if (old == null) {
         countSections(pos, 1);
      }

      Minecraft.getInstance().levelRenderer.setBlocksDirty(pos.getX() - 1, pos.getY() - 1, pos.getZ() - 1, pos.getX() + 1, pos.getY() + 1, pos.getZ() + 1);
   }

   @SubscribeEvent
   static void unload(Unload e) {
      if (e.getLevel().isClientSide()) {
         Fragments.clear(e.getChunk().getPos());
         Map<Long, ClientScars.Surface> entries = chunks.remove(e.getChunk().getPos().toLong());
         if (entries != null) {
            entries.keySet().forEach(key -> countSections(BlockPos.of(key), -1));
         }
      }
   }

   @SubscribeEvent
   static void leave(net.minecraftforge.event.level.LevelEvent.Unload e) {
      if (e.getLevel().isClientSide()) {
         Fragments.clear();
         chunks.clear();
         sectionCounts.clear();
      }
   }

   record Surface(BitSet holes, List<Scuff> marks, int seed) {
   }
}
