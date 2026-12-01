package dev.perforation;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.AxisDirection;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class Fracture {
   private static final BitSet BOUNDARY = new BitSet();

   private Fracture() {
   }

   public static List<BitSet> components(BitSet cells) {
      BitSet unseen = (BitSet)cells.clone();
      ArrayList<BitSet> parts = new ArrayList<>();
      int[] queue = new int[cells.cardinality()];

      int first;
      while ((first = unseen.nextSetBit(0)) >= 0) {
         BitSet part = new BitSet();
         int tail = 1;
         queue[0] = first;
         unseen.clear(first);

         for (int head = 0; head < tail; head++) {
            int i = queue[head];
            part.set(i);
            if ((i & 15) > 0) {
               tail = visit(i - 1, unseen, queue, tail);
            }

            if ((i & 15) < 15) {
               tail = visit(i + 1, unseen, queue, tail);
            }

            if ((i & 240) > 0) {
               tail = visit(i - 16, unseen, queue, tail);
            }

            if ((i & 240) < 240) {
               tail = visit(i + 16, unseen, queue, tail);
            }

            if (i >= 256) {
               tail = visit(i - 256, unseen, queue, tail);
            }

            if (i < 3840) {
               tail = visit(i + 256, unseen, queue, tail);
            }
         }

         parts.add(part);
      }

      return parts;
   }

   private static int visit(int i, BitSet unseen, int[] queue, int tail) {
      if (unseen.get(i)) {
         unseen.clear(i);
         queue[tail++] = i;
      }

      return tail;
   }

   static void detach(ServerLevel level, BlockPos pos, BitSet solid, BitSet before, BlockScar scar) {
      if (!before.equals(scar.holes)) {
         BitSet original = (BitSet)solid.clone();
         original.andNot(before);
         BitSet after = (BitSet)original.clone();
         after.andNot(scar.holes);
         if (!after.isEmpty()) {
            List<BitSet> parts = components(after);
            BitSet removed = (BitSet)scar.holes.clone();
            removed.andNot(before);
            if (parts.size() != 1 || removed.intersects(BOUNDARY)) {
               BitSet anchors = anchors(level, pos);
               if (parts.size() != 1 || removed.intersects(anchors)) {
                  for (BitSet parent : components(original)) {
                     if (parent.intersects(removed)) {
                        BitSet base = null;
                        if (!parent.intersects(anchors)) {
                           int lowest = 16;

                           for (BitSet part : parts) {
                              if (parent.get(part.nextSetBit(0))) {
                                 int y = lowest(part);
                                 if (y < lowest || y == lowest && part.cardinality() > base.cardinality()) {
                                    lowest = y;
                                    base = part;
                                 }
                              }
                           }
                        }

                        for (BitSet partx : parts) {
                           if (partx != base && parent.get(partx.nextSetBit(0)) && !partx.intersects(anchors)) {
                              scar.holes.or(partx);
                              scar.detached.or(partx);
                              FragmentEntity.release(level, pos, scar, partx);
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   static boolean recheck(ServerLevel level, BlockPos pos, BlockScar scar) {
      if (!scar.holes.isEmpty() && scar.removedState == null) {
         VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
         int count = scar.holes.cardinality();
         if (count != scar.checkedHoleCount || shape != scar.checkedShape) {
            ArrayList<List<BitSet>> groups = new ArrayList<>();
            BitSet solid = Grid.solid(shape);

            for (BitSet original : components(solid)) {
               if (original.intersects(scar.holes)) {
                  original.andNot(scar.holes);
                  List<BitSet> parts = components(original);
                  if (parts.size() > 1) {
                     groups.add(parts);
                  }
               }
            }

            scar.supportGroups = groups;
            scar.checkedHoleCount = count;
            scar.checkedShape = shape;
         }

         if (scar.supportGroups.isEmpty()) {
            return false;
         } else {
            BitSet support = anchors(level, pos);

            for (List<BitSet> parts : scar.supportGroups) {
               BitSet base = null;
               if (parts.stream().noneMatch(partx -> partx.intersects(support))) {
                  for (BitSet part : parts) {
                     if (base == null || lowest(part) < lowest(base) || lowest(part) == lowest(base) && part.cardinality() > base.cardinality()) {
                        base = part;
                     }
                  }
               }

               for (BitSet partx : parts) {
                  if (partx != base && !partx.intersects(support)) {
                     scar.holes.or(partx);
                     scar.detached.or(partx);
                     FragmentEntity.release(level, pos, scar, partx);
                  }
               }
            }

            return scar.holes.cardinality() != count;
         }
      } else {
         return false;
      }
   }

   private static int lowest(BitSet part) {
      int y = 15;

      for (int i = part.nextSetBit(0); i >= 0 && y > 0; i = part.nextSetBit(i + 1)) {
         y = Math.min(y, i >> 4 & 15);
      }

      return y;
   }

   private static BitSet anchors(ServerLevel level, BlockPos pos) {
      BitSet result = new BitSet();

      for (Direction face : Direction.values()) {
         BlockPos next = pos.relative(face);
         LevelChunk chunk = level.getChunkSource().getChunkNow(next.getX() >> 4, next.getZ() >> 4);
         BitSet neighbor = null;
         if (chunk != null) {
            VoxelShape shape = chunk.getBlockState(next).getCollisionShape(level, next);
            if (shape.isEmpty()) {
               continue;
            }

            neighbor = Grid.solid(shape);
            if (!Scars.get(chunk).entries.isEmpty()) {
               BlockScar scar = Scars.get(chunk).entries.get(next.asLong());
               if (scar != null) {
                  neighbor.andNot(scar.holes);
               }
            }
         }

         int edge = face.getAxisDirection() == AxisDirection.POSITIVE ? 15 : 0;
         int offset = 15 * Grid.index(face.getStepX(), face.getStepY(), face.getStepZ());

         for (int v = 0; v < 16; v++) {
            for (int u = 0; u < 16; u++) {
               int cell = switch (face.getAxis()) {
                  case X -> Grid.index(edge, u, v);
                  case Y -> Grid.index(u, edge, v);
                  case Z -> Grid.index(u, v, edge);

               };
               if (neighbor == null || neighbor.get(cell - offset)) {
                  result.set(cell);
               }
            }
         }
      }

      return result;
   }

   static {
      for (int i = 0; i < 4096; i++) {
         int x = i & 15;
         int y = i >> 4 & 15;
         int z = i >> 8;
         if (x == 0 || x == 15 || y == 0 || y == 15 || z == 0 || z == 15) {
            BOUNDARY.set(i);
         }
      }
   }
}
