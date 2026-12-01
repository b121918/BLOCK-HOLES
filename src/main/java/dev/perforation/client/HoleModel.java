package dev.perforation.client;

import dev.perforation.Grid;
import dev.perforation.ModHoles;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.IdentityHashMap;
import java.util.List;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import net.minecraftforge.client.event.EntityRenderersEvent.RegisterRenderers;
import net.minecraftforge.client.event.ModelEvent.ModifyBakingResult;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;

@EventBusSubscriber(modid = "visceral_block_holes", value = Dist.CLIENT, bus = Bus.MOD)
public final class HoleModel extends BakedModelWrapper<BakedModel> {
   private static final ModelProperty<HoleModel.Damage> DAMAGE = new ModelProperty();

   private HoleModel(BakedModel original) {
      super(original);
   }

   @SubscribeEvent
   static void fragments(RegisterRenderers event) {
      event.registerEntityRenderer(ModHoles.FRAGMENT.get(), Fragments.Renderer::new);
   }

   @SubscribeEvent
   static void wrap(ModifyBakingResult event) {
      IdentityHashMap<BakedModel, HoleModel> cache = new IdentityHashMap<>();
      event.getModels()
         .replaceAll(
            (id, model) -> id instanceof net.minecraft.client.resources.model.ModelResourceLocation modelId && !modelId.getVariant().equals("inventory") && !modelId.getVariant().equals("standalone") && !model.isCustomRenderer()
               ? (BakedModel)cache.computeIfAbsent(model, HoleModel::new)
               : model
         );
   }

   public ModelData getModelData(BlockAndTintGetter view, BlockPos pos, BlockState state, ModelData data) {
      ModelData base = this.originalModel.getModelData(view, pos, state, data);
      if (!ClientScars.affectsSection(pos)) {
         return base;
      } else {
         ClientScars.Surface surface = ClientScars.get(pos);
         int neighbors = 0;

         for (Direction face : Direction.values()) {
            BlockPos next = pos.relative(face);
            ClientScars.Surface neighbor = ClientScars.get(next);
            if (neighbor != null && !neighbor.holes().isEmpty() && !Block.shouldRenderFace(state, view, pos, face, next)) {
               neighbors |= 1 << face.ordinal();
            }
         }

         if (surface == null && neighbors == 0) {
            return base;
         } else {
            BitSet solid = surface == null ? null : Grid.solid(state.getCollisionShape(view, pos));
            return base.derive().with(DAMAGE, new HoleModel.Damage(surface, solid, neighbors)).build();
         }
      }
   }

   public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random, ModelData data, RenderType layer) {
      HoleModel.Damage damage = (HoleModel.Damage)data.get(DAMAGE);
      List<BakedQuad> originals = this.originalModel.getQuads(state, side, random, data, layer);
      if (damage == null) {
         return originals;
      } else {
         List<BakedQuad> result = new ArrayList<>();
         outerQuads(originals, damage.surface, result);
         if (side == null) {
            for (Direction face : Direction.values()) {
               if ((damage.openNeighbors & 1 << face.ordinal()) != 0) {
                  outerQuads(this.originalModel.getQuads(state, face, random, data, layer), damage.surface, result);
               }

               if (damage.surface != null && !damage.surface.holes().isEmpty()) {
                  Mesh.walls(damage.solid, damage.surface.holes(), face, result);
               }
            }
         }

         return result;
      }
   }

   private static void outerQuads(List<BakedQuad> source, ClientScars.Surface surface, List<BakedQuad> out) {
      if (surface == null) {
         out.addAll(source);
      } else {
         for (BakedQuad quad : source) {
            Mesh.cutFace(quad, surface, out);
         }
      }
   }

   private record Damage(ClientScars.Surface surface, BitSet solid, int openNeighbors) {
   }
}
