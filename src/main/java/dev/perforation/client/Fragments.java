package dev.perforation.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.perforation.ChipFlight;
import dev.perforation.FragmentBody;
import dev.perforation.FragmentEntity;
import dev.perforation.Grid;
import dev.perforation.ScarPacket;
import dev.perforation.Scuff;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.client.ChunkRenderTypeSet;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent.Stage;
import net.minecraftforge.client.model.data.ModelData;
import org.joml.Quaterniond;
import org.joml.Quaternionf;
import org.joml.Vector3d;

@EventBusSubscriber(modid = "visceral_block_holes", value = Dist.CLIENT)
public final class Fragments {
   private static final Map<BlockPos, Fragments.Damage> active = new HashMap<>();
   private static final Map<BlockPos, List<ChipFlight>> pending = new HashMap<>();
   private static final float[] BRIGHTNESS = new float[]{1.0F, 1.0F, 1.0F, 1.0F};
   private static final Direction[] FACES = Direction.values();

   public static void launch(ChipFlight flight) {
      pending.computeIfAbsent(flight.origin(), pos -> new ArrayList<>()).add(flight);
   }

   static void update(ClientLevel level, ScarPacket packet) {
      BlockPos pos = packet.pos();
      BlockState state = Block.stateById(packet.stateId());
      Fragments.Damage damage = active.get(pos);
      BitSet missing = BitSet.valueOf(packet.mask());
      if (damage == null || damage.state != state || !contains(missing, damage.missing)) {
         damage = new Fragments.Damage(level, pos, state);
         active.put(pos, damage);
      }

      damage.missing = packet.removed() ? (BitSet)damage.solid.clone() : missing;
      damage.marks = packet.marks();
      damage.removed = packet.removed();
      damage.until = packet.recoverAt();
      int oldStage = damage.stage;
      damage.stage = -1;
      setStage(pos, damage, level.getGameTime(), oldStage > 0);
   }

   private static boolean contains(BitSet whole, BitSet subset) {
      if (subset == null) {
         return true;
      } else {
         BitSet extra = (BitSet)subset.clone();
         extra.andNot(whole);
         return extra.isEmpty();
      }
   }

   static void clear(BlockPos pos) {
      active.remove(pos);
      pending.remove(pos);
   }

   static void clear(ChunkPos chunk) {
      active.keySet().removeIf(pos -> ChunkPos.asLong(pos) == chunk.toLong());
      pending.keySet().removeIf(pos -> ChunkPos.asLong(pos) == chunk.toLong());
   }

   static void clear() {
      active.clear();
      pending.clear();
   }

   private static void setStage(BlockPos pos, Fragments.Damage damage, long now, boolean reset) {
      long left = damage.until - now;
      int stage = left > 10L ? 0 : (left > 5L ? 1 : 2);
      if (stage != damage.stage) {
         int previous = damage.stage;
         damage.stage = stage;
         BitSet holes = Repair.remaining(damage.solid, damage.missing, stage);
         List<Scuff> marks = damage.marks;
         if (stage > 0) {
            float amount = stage == 1 ? 0.65F : 0.35F;
            marks = marks.stream().map(m -> new Scuff(m.face(), m.u(), m.v(), m.r() * amount, m.depth() * amount)).toList();
         }

         if (stage != 0 || previous > 0 || reset) {
            for (Fragments.Piece piece : damage.pieces) {
               piece.mesh = null;
            }
         }

         if (damage.removed) {
            if (stage > 0) {
               BitSet present = (BitSet)damage.solid.clone();
               present.andNot(holes);
               damage.rebuilding = bake(pos, damage, present, marks);
            } else {
               damage.rebuilding = List.of();
            }
         } else {
            ClientScars.show(pos, new ClientScars.Surface(holes, marks, pos.hashCode()));
         }
      }
   }

   @SubscribeEvent
   static void tick(ClientTickEvent event) {
      if (event.phase != TickEvent.Phase.END) return;
      ClientLevel level = Minecraft.getInstance().level;
      if (level != null && !active.isEmpty()) {
         Fragments.Collision world = new Fragments.Collision(level);
         long now = level.getGameTime();
         active.forEach((pos, damage) -> {
            List<ChipFlight> flights = pending.remove(pos);
            if (flights != null) {
               for (ChipFlight flight : flights) {
                  BitSet cells = BitSet.valueOf(flight.cells());
                  Fragments.Piece piece = new Fragments.Piece(pos, cells);
                  piece.body.push(flight.impulse(), cells.cardinality());
                  damage.pieces.add(piece);
               }
            }

            setStage(pos, damage, now, false);

            for (Fragments.Piece piece : damage.pieces) {
               piece.body.step(world, now);
            }
         });
      }
   }

   private static List<BakedQuad> bake(BlockPos pos, Fragments.Damage damage, BitSet cells, List<Scuff> marks) {
      if (cells.isEmpty()) {
         return List.of();
      } else {
         Minecraft mc = Minecraft.getInstance();
         BakedModel model = mc.getBlockRenderer().getBlockModel(damage.state);
         BitSet hidden = (BitSet)damage.solid.clone();
         hidden.andNot(cells);
         ClientScars.Surface surface = new ClientScars.Surface(hidden, marks, pos.hashCode());
         ArrayList<BakedQuad> quads = new ArrayList<>();
         ModelData data = mc.level.getModelDataManager().getAt(pos);
         if (data == null) {
            data = ModelData.EMPTY;
         }

         RandomSource random = RandomSource.create();
         long seed = damage.state.getSeed(pos);

         for (int i = 0; i <= FACES.length; i++) {
            Direction face = i == FACES.length ? null : FACES[i];
            random.setSeed(seed);

            for (BakedQuad quad : model.getQuads(damage.state, face, random, data, null)) {
               Mesh.cutFace(quad, surface, quads);
            }

            if (face != null) {
               Mesh.walls(damage.solid, hidden, face, quads);
            }
         }

         return quads;
      }
   }

   private static void trim(BitSet visible, int stage) {
      int trim = visible.cardinality() * stage / 3;

      for (int y = 0; y < 16 && trim > 0; y++) {
         for (int i = visible.nextSetBit(0); i >= 0 && trim > 0; i = visible.nextSetBit(i + 1)) {
            if ((i >> 4 & 15) == y) {
               visible.clear(i);
               trim--;
            }
         }
      }
   }

   @SubscribeEvent
   static void render(RenderLevelStageEvent event) {
      if (event.getStage() == Stage.AFTER_BLOCK_ENTITIES && !active.isEmpty()) {
         Minecraft mc = Minecraft.getInstance();
         Vec3 eye = event.getCamera().getPosition();
         PoseStack stack = event.getPoseStack();
         float partial = event.getPartialTick();
         active.forEach(
            (pos, damage) -> {
               if (!damage.rebuilding.isEmpty()
                  && mc.level.getBlockState(pos) == damage.state.getFluidState().createLegacyBlock()
                  && event.getFrustum().isVisible(new AABB(pos))) {
                  stack.pushPose();
                  stack.translate(pos.getX() - eye.x, pos.getY() - eye.y, pos.getZ() - eye.z);
                  draw(mc, stack, pos, pos, damage, damage.rebuilding);
                  stack.popPose();
               }

               for (Fragments.Piece piece : damage.pieces) {
                  FragmentBody body = piece.body;
                  Vector3d center = body.previous.lerp(body.position, partial, new Vector3d());
                  if (event.getFrustum().isVisible(new AABB(center.x - 1.8, center.y - 1.8, center.z - 1.8, center.x + 1.8, center.y + 1.8, center.z + 1.8))) {
                     if (piece.mesh == null) {
                        BitSet visible = (BitSet)piece.cells.clone();
                        trim(visible, damage.stage);
                        piece.mesh = bake(pos, damage, visible, damage.marks);
                     }

                     stack.pushPose();
                     stack.translate(center.x - eye.x, center.y - eye.y, center.z - eye.z);
                     Quaterniond rotation = body.previousRotation.slerp(body.rotation, partial, new Quaterniond());
                     stack.mulPose(new Quaternionf(rotation));
                     stack.translate(-body.center.x, -body.center.y, -body.center.z);
                     draw(mc, stack, pos, BlockPos.containing(center.x, center.y, center.z), damage, piece.mesh);
                     stack.popPose();
                  }
               }
            }
         );
      }
   }

   private static void draw(Minecraft mc, PoseStack stack, BlockPos source, BlockPos lightPos, Fragments.Damage damage, List<BakedQuad> mesh) {
      VertexConsumer buffer = mc.renderBuffers().bufferSource().getBuffer(damage.layer);
      int light = LevelRenderer.getLightColor(mc.level, lightPos);
      if (mc.level.getBlockState(lightPos).isSolidRender(mc.level, lightPos)) {
         int sky = LightTexture.sky(light);
         int block = LightTexture.block(light);

         for (Direction face : FACES) {
            int neighbor = LevelRenderer.getLightColor(mc.level, lightPos.relative(face));
            sky = Math.max(sky, LightTexture.sky(neighbor));
            block = Math.max(block, LightTexture.block(neighbor));
         }

         light = LightTexture.pack(block, sky);
      }

      int[] lights = new int[]{light, light, light, light};

      for (BakedQuad quad : mesh) {
         int rgb = quad.isTinted() ? mc.getBlockColors().getColor(damage.state, mc.level, source, quad.getTintIndex()) : 16777215;
         float shade = mc.level.getShade(quad.getDirection(), quad.isShade()) / 255.0F;
         buffer.putBulkData(
            stack.last(),
            quad,
            BRIGHTNESS,
            (rgb >> 16 & 0xFF) * shade,
            (rgb >> 8 & 0xFF) * shade,
            (rgb & 0xFF) * shade,
            lights,
            OverlayTexture.NO_OVERLAY,
            true
         );
      }
   }

   private static final class Collision implements FragmentBody.Collision {
      final ClientLevel level;
      final Long2ObjectOpenHashMap<BitSet> shapes = new Long2ObjectOpenHashMap();
      final MutableBlockPos cursor = new MutableBlockPos();

      Collision(ClientLevel level) {
         this.level = level;
      }

      @Override
      public boolean solid(double x, double y, double z) {
         this.cursor.set(x, y, z);
         long key = this.cursor.asLong();
         BitSet cells = (BitSet)this.shapes.get(key);
         if (cells == null) {
            cells = Grid.solid(this.level.getBlockState(this.cursor).getCollisionShape(this.level, this.cursor));
            Fragments.Damage damage = Fragments.active.get(this.cursor);
            if (damage != null) {
               cells.andNot(damage.missing);
            }

            this.shapes.put(key, cells);
         }

         return cells.get(Grid.index(Mth.floor(x * 16.0) & 15, Mth.floor(y * 16.0) & 15, Mth.floor(z * 16.0) & 15));
      }
   }

   private static final class Damage {
      final BlockState state;
      final BitSet solid;
      final ArrayList<Fragments.Piece> pieces = new ArrayList<>();
      BitSet missing;
      long until;
      final RenderType layer;
      int stage = -1;
      boolean removed;
      List<Scuff> marks;
      List<BakedQuad> rebuilding = List.of();

      Damage(ClientLevel level, BlockPos pos, BlockState state) {
         this.state = state;
         this.solid = Grid.solid(state.getCollisionShape(level, pos));
         BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
         ChunkRenderTypeSet layers = model.getRenderTypes(state, RandomSource.create(state.getSeed(pos)), ModelData.EMPTY);
         this.layer = layers.contains(RenderType.translucent()) ? Sheets.translucentCullBlockSheet() : Sheets.cutoutBlockSheet();
      }
   }

   private static final class Piece {
      final BitSet cells;
      final FragmentBody body;
      List<BakedQuad> mesh;

      Piece(BlockPos pos, BitSet cells) {
         this.cells = cells;
         this.body = new FragmentBody(pos, cells);
      }
   }

   public static final class Renderer extends EntityRenderer<FragmentEntity> {
      private final Map<FragmentEntity, Fragments.Renderer.Model> models = new WeakHashMap<>();

      public Renderer(Context ctx) {
         super(ctx);
      }

      public ResourceLocation getTextureLocation(FragmentEntity entity) {
         return InventoryMenu.BLOCK_ATLAS;
      }

      public void render(FragmentEntity entity, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
         if (entity.body() != null) {
            Minecraft mc = Minecraft.getInstance();
            long left = entity.deadline() - entity.level().getGameTime();
            int stage = entity.deadline() != 0L && left <= 10L ? (left > 5L ? 1 : 2) : 0;
            Fragments.Renderer.Model model = this.models.get(entity);
            if (model == null || model.stage() != stage) {
               Fragments.Damage damage = model == null ? new Fragments.Damage(mc.level, entity.origin(), entity.material()) : model.damage();
               BitSet visible = (BitSet)entity.cells().clone();
               Fragments.trim(visible, stage);
               model = new Fragments.Renderer.Model(damage, stage, Fragments.bake(entity.origin(), damage, visible, entity.marks()));
               this.models.put(entity, model);
            }

            stack.pushPose();
            stack.mulPose(entity.orientation());
            Vector3d center = entity.body().center;
            stack.translate(-center.x, -center.y, -center.z);
            Fragments.draw(mc, stack, entity.origin(), entity.blockPosition(), model.damage(), model.mesh());
            stack.popPose();
         }
      }

      private record Model(Fragments.Damage damage, int stage, List<BakedQuad> mesh) {
      }
   }
}
