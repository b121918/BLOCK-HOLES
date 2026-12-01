package dev.perforation.client;

import dev.perforation.Grid;
import dev.perforation.Scuff;
import it.unimi.dsi.fastutil.HashCommon;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.BlockFaceUV;
import net.minecraft.client.renderer.block.model.FaceBakery;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.Direction.AxisDirection;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import org.joml.Vector3f;

final class Mesh {
   private static final ResourceLocation INNER_WALL = new ResourceLocation("visceral_block_holes", "block/hole_interior");
   private static final int N = 16;
   private static final FaceBakery BAKER = new FaceBakery();

   private static void rectangles(boolean[][] cells, Mesh.Rect emit) {
      for (int v = 0; v < cells.length; v++) {
         for (int u = 0; u < cells[v].length; u++) {
            if (cells[v][u]) {
               int w = 1;
               int h = 1;

               while (u + w < cells[v].length && cells[v][u + w]) {
                  w++;
               }

               label51:
               while (v + h < cells.length) {
                  for (int i = 0; i < w; i++) {
                     if (!cells[v + h][u + i]) {
                        break label51;
                     }
                  }

                  h++;
               }

               for (int j = 0; j < h; j++) {
                  Arrays.fill(cells[v + j], u, u + w, false);
               }

               emit.take(u, v, w, h);
            }
         }
      }
   }

   private static float component(int[] d, int stride, int vertex, int k) {
      return Float.intBitsToFloat(d[vertex * stride + k]);
   }

   private static float interp(int[] d, int stride, int k, float u, float v) {
      float a = component(d, stride, 0, k);
      float b = component(d, stride, 1, k);
      float c = component(d, stride, 2, k);
      float e = component(d, stride, 3, k);
      return (1.0F - v) * ((1.0F - u) * a + u * b) + v * ((1.0F - u) * e + u * c);
   }

   private static int steps(int[] d, int s, int to) {
      float max = 0.0F;

      for (int k = 0; k < 3; k++) {
         max = Math.max(max, Math.abs(component(d, s, to, k) - component(d, s, 0, k)));
      }

      return net.minecraft.util.Mth.clamp((int)Math.round(max * 16.0F), 1, 16);
   }

   static void cutFace(BakedQuad quad, ClientScars.Surface surface, List<BakedQuad> out) {
      int[] src = quad.getVertices();
      int stride = src.length / 4;
      int width = steps(src, stride, 1);
      int height = steps(src, stride, 3);
      Direction side = quad.getDirection();
      int face = Scuff.face(side);
      List<Scuff> marks = surface.marks().stream().filter(m -> m.face() == face).toList();
      if (marks.isEmpty() && surface.holes().isEmpty()) {
         out.add(quad);
      } else {
         boolean[][] open = new boolean[height][width];

         for (int v = 0; v < height; v++) {
            for (int u = 0; u < width; u++) {
               float fu = (u + 0.5F) / width;
               float fv = (v + 0.5F) / height;
               float x = interp(src, stride, 0, fu, fv);
               float y = interp(src, stride, 1, fu, fv);
               float z = interp(src, stride, 2, fu, fv);
               open[v][u] = Grid.occupied(
                  surface.holes(),
                  (int)Math.floor(x * 16.0F - side.getStepX() * 0.001),
                  (int)Math.floor(y * 16.0F - side.getStepY() * 0.001),
                  (int)Math.floor(z * 16.0F - side.getStepZ() * 0.001)
               );
            }
         }

         int cols = width * 2;
         int rows = height * 2;
         float[][] depth = new float[rows + 1][cols + 1];
         if (!marks.isEmpty()) {
            for (int j = 1; j < rows; j++) {
               for (int i = 1; i < cols; i++) {
                  if (!open[j / 2][i / 2] && !open[(j - 1) / 2][i / 2] && !open[j / 2][(i - 1) / 2] && !open[(j - 1) / 2][(i - 1) / 2]) {
                     float u = (float)i / cols;
                     float v = (float)j / rows;
                     float x = interp(src, stride, 0, u, v);
                     float y = interp(src, stride, 1, u, v);
                     float z = interp(src, stride, 2, u, v);
                     depth[j][i] = chipDepth(marks, face, surface.seed(), face / 2 == 0 ? y : x, face / 2 == 2 ? y : z);
                  }
               }
            }
         }

         boolean[][] plain = new boolean[rows][cols];
         int pristine = 0;

         for (int j = 0; j < rows; j++) {
            for (int ix = 0; ix < cols; ix++) {
               if (!open[j / 2][ix / 2]) {
                  float a = depth[j][ix];
                  float b = depth[j][ix + 1];
                  float c = depth[j + 1][ix + 1];
                  float d = depth[j + 1][ix];
                  if (a + b + c + d == 0.0F) {
                     plain[j][ix] = true;
                     pristine++;
                  } else {
                     bake(quad, (float)ix / cols, (float)j / rows, (float)(ix + 1) / cols, (float)(j + 1) / rows, new float[]{a, b, c, d}, out);
                  }
               }
            }
         }

         if (pristine == rows * cols) {
            out.add(quad);
         } else {
            rectangles(plain, (u, v, w, h) -> bake(quad, (float)u / cols, (float)v / rows, (float)(u + w) / cols, (float)(v + h) / rows, null, out));
         }
      }
   }

   private static float chipDepth(List<Scuff> marks, int face, int seed, float u, float v) {
      float deepest = 0.0F;
      int grain = HashCommon.murmurHash3(seed ^ Math.round(u * 32.0F) * 73856093 ^ Math.round(v * 32.0F) * 19349663);

      for (Scuff mark : marks) {
         float dx = u - (mark.u() + 1.0F) * 0.5F;
         float dy = v - (mark.v() + 1.0F) * 0.5F;
         float radius = 0.022F + 0.35F * mark.r();
         if (!(Math.abs(dx) > radius * 1.6F) && !(Math.abs(dy) > radius * 1.6F)) {
            int direction = HashCommon.murmurHash3(seed ^ face ^ Math.round(mark.u() * 8.0F) * 31 ^ Math.round(mark.v() * 8.0F) * 127);
            if ((direction & 1) != 0) {
               float swap = dx;
               dx = dy;
               dy = swap;
            }

            if ((direction & 2) != 0) {
               dx = -dx;
            }

            if ((direction & 4) != 0) {
               dy = -dy;
            }

            float along = dx * (dx > 0.0F ? 0.7F : 1.16F);
            float across = (dy - 0.26F * dx) * 1.27F;
            float distance = Math.max(Math.abs(along), Math.abs(across)) + 0.3F * Math.min(Math.abs(along), Math.abs(across));
            float edge = radius * (0.88F + 0.23F * ((grain >>> 24) / 255.0F));
            if (!(distance >= edge)) {
               float level = distance < edge * 0.43F ? 1.0F : 0.47F;
               deepest = Math.max(deepest, level * (0.005F + 0.12F * mark.r()) * mark.depth());
            }
         }
      }

      return deepest;
   }

   private static Vector3f point(int[] data, int stride, int index) {
      return new Vector3f(component(data, stride, index, 0), component(data, stride, index, 1), component(data, stride, index, 2));
   }

   private static void bake(BakedQuad quad, float u0, float v0, float u1, float v1, float[] depths, List<BakedQuad> out) {
      int[] src = quad.getVertices();
      int[] dst = (int[])src.clone();
      int stride = src.length / 4;
      Direction side = quad.getDirection();

      for (int i = 0; i < 4; i++) {
         float a = i != 1 && i != 2 ? u0 : u1;
         float b = i >= 2 ? v1 : v0;
         int offset = i * stride;
         float depth = depths == null ? 0.0F : depths[i];
         dst[offset] = Float.floatToRawIntBits(interp(src, stride, 0, a, b) - side.getStepX() * depth);
         dst[offset + 1] = Float.floatToRawIntBits(interp(src, stride, 1, a, b) - side.getStepY() * depth);
         dst[offset + 2] = Float.floatToRawIntBits(interp(src, stride, 2, a, b) - side.getStepZ() * depth);
         dst[offset + 4] = Float.floatToRawIntBits(interp(src, stride, 4, a, b));
         dst[offset + 5] = Float.floatToRawIntBits(interp(src, stride, 5, a, b));
      }

      if (depths != null) {
         Vector3f normal = point(dst, stride, 2).sub(point(dst, stride, 0)).cross(point(dst, stride, 3).sub(point(dst, stride, 1))).normalize();
         if (normal.dot(side.getStepX(), side.getStepY(), side.getStepZ()) < 0.0F) {
            normal.negate();
         }

         int packed = Math.round(normal.x * 127.0F) & 0xFF | (Math.round(normal.y * 127.0F) & 0xFF) << 8 | (Math.round(normal.z * 127.0F) & 0xFF) << 16;
         float depth = (depths[0] + depths[1] + depths[2] + depths[3]) * 0.25F;
         float light = net.minecraft.util.Mth.clamp(0.99F - 2.2F * depth + 0.25F * (normal.y - side.getStepY()) - 0.11F * (normal.x - side.getStepX()), 0.74F, 1.08F);

         for (int i = 0; i < 4; i++) {
            int offset = i * stride;
            int rgba = dst[offset + 3];
            float residue = Math.min(0.14F, 4.0F * depths[i]);
            float shade = light * (1.0F - residue);
            int r = Math.min(255, Math.round((rgba & 0xFF) * shade));
            int g = Math.min(255, Math.round((rgba >>> 8 & 0xFF) * shade));
            int b = Math.min(255, Math.round((rgba >>> 16 & 0xFF) * shade));
            dst[offset + 3] = rgba & 0xFF000000 | r | g << 8 | b << 16;
            dst[offset + 7] = dst[offset + 7] & 0xFF000000 | packed;
         }
      }

      out.add(new BakedQuad(dst, quad.getTintIndex(), side, quad.getSprite(), quad.isShade(), quad.hasAmbientOcclusion()));
   }

   static void walls(BitSet solid, BitSet holes, Direction f, List<BakedQuad> out) {
      TextureAtlasSprite sprite = (TextureAtlasSprite)Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(INNER_WALL);
      boolean[][][] planes = new boolean[17][][];

      for (int i = holes.nextSetBit(0); i >= 0; i = holes.nextSetBit(i + 1)) {
         int x = (i & 15) - f.getStepX();
         int y = (i >> 4 & 15) - f.getStepY();
         int z = (i >> 8) - f.getStepZ();
         if (Grid.occupied(solid, x, y, z) && !holes.get(Grid.index(x, y, z))) {
            int plane = f.getAxis().choose(x, y, z) + (f.getAxisDirection() == AxisDirection.POSITIVE ? 1 : 0);
            int u = f.getAxis() == Axis.X ? z : x;
            int v = f.getAxis() == Axis.Y ? z : y;
            if (planes[plane] == null) {
               planes[plane] = new boolean[16][16];
            }

            planes[plane][v][u] = true;
         }
      }

      for (int p = 0; p <= 16; p++) {
         if (planes[p] != null) {
            int plane = p;
            rectangles(planes[p], (ux, vx, w, h) -> {
               Vector3f lo;
               Vector3f hi;
               switch (f.getAxis()) {
                  case X:
                     lo = new Vector3f(plane, vx, ux);
                     hi = new Vector3f(plane, vx + h, ux + w);
                     break;
                  case Y:
                     lo = new Vector3f(ux, plane, vx);
                     hi = new Vector3f(ux + w, plane, vx + h);
                     break;
                  default:
                     lo = new Vector3f(ux, vx, plane);
                     hi = new Vector3f(ux + w, vx + h, plane);
               }

               BlockElementFace face = new BlockElementFace(null, -1, "", new BlockFaceUV(new float[]{ux, vx, ux + w, vx + h}, 0));
               out.add(BAKER.bakeQuad(lo, hi, face, sprite, f, BlockModelRotation.X0_Y0, null, true, INNER_WALL));
            });
         }
      }
   }

   private interface Rect {
      void take(int var1, int var2, int var3, int var4);
   }
}
