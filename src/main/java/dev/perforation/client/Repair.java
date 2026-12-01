package dev.perforation.client;

import dev.perforation.Grid;
import java.util.ArrayList;
import java.util.BitSet;
import net.minecraft.core.Direction;

final class Repair {
   private static final Direction[] FACES = Direction.values();

   static BitSet remaining(BitSet solid, BitSet missing, int stage) {
      if (stage != 0 && !missing.isEmpty()) {
         BitSet open = (BitSet)missing.clone();
         ArrayList<BitSet> layers = new ArrayList<>();
         BitSet material = (BitSet)solid.clone();
         material.andNot(open);

         while (!open.isEmpty()) {
            BitSet edge = new BitSet();

            for (int i = open.nextSetBit(0); i >= 0; i = open.nextSetBit(i + 1)) {
               int x = i & 15;
               int y = i >> 4 & 15;
               int z = i >> 8;

               for (Direction face : FACES) {
                  if (Grid.occupied(material, x + face.getStepX(), y + face.getStepY(), z + face.getStepZ())) {
                     edge.set(i);
                     break;
                  }
               }
            }

            if (edge.isEmpty()) {
               int floor = 15;

               for (int i = open.nextSetBit(0); i >= 0; i = open.nextSetBit(i + 1)) {
                  floor = Math.min(floor, i >> 4 & 15);
               }

               for (int i = open.nextSetBit(0); i >= 0; i = open.nextSetBit(i + 1)) {
                  if ((i >> 4 & 15) == floor) {
                     edge.set(i);
                  }
               }
            }

            open.andNot(edge);
            material.or(edge);
            layers.add(edge);
         }

         BitSet result = (BitSet)missing.clone();
         int count = (layers.size() * stage + 2) / 3;

         for (int j = 0; j < Math.min(count, layers.size() - 1); j++) {
            result.andNot(layers.get(j));
         }

         return result;
      } else {
         return missing;
      }
   }
}
