package dev.perforation.client;

import dev.perforation.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.client.renderer.RenderType;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.*;

@EventBusSubscriber(modid=ModHoles.ID,value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class HoleModel extends BakedModelWrapper<BakedModel> {
    private static final ModelProperty<Damage> DAMAGE = new ModelProperty<>();
    private record Damage(ClientScars.Surface surface, BitSet solid, int openNeighbors) {}
    private HoleModel(BakedModel original) { super(original); }

    @SubscribeEvent static void wrap(ModelEvent.ModifyBakingResult event) {
        var cache = new IdentityHashMap<BakedModel,HoleModel>();
        event.getModels().replaceAll((id, model) -> id.getVariant().equals("inventory") || id.getVariant().equals("standalone") || model.isCustomRenderer()
            ? model : cache.computeIfAbsent(model,HoleModel::new));
    }

    @Override public ModelData getModelData(BlockAndTintGetter view, BlockPos pos, BlockState state, ModelData data) {
        var base = originalModel.getModelData(view,pos,state,data);
        if (!ClientScars.affectsSection(pos)) return base;
        var surface=ClientScars.get(pos);
        int neighbors=0;
        for (Direction face : Direction.values()) {
            BlockPos next=pos.relative(face);
            var neighbor=ClientScars.get(next);
            if (neighbor!=null && !neighbor.holes().isEmpty() && !net.minecraft.world.level.block.Block.shouldRenderFace(state,view,pos,face,next))
                neighbors |= 1 << face.ordinal();
        }
        if (surface==null && neighbors==0) return base;
        BitSet solid=surface==null ? null : Grid.solid(state.getCollisionShape(view,pos));
        return base.derive().with(DAMAGE,new Damage(surface,solid,neighbors)).build();
    }

    @Override public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random, ModelData data, RenderType layer) {
        var damage=data.get(DAMAGE);
        List<BakedQuad> originals=originalModel.getQuads(state,side,random,data,layer);
        if (damage==null) return originals;
        List<BakedQuad> result=new ArrayList<>();
        outerQuads(originals,damage.surface,result);
        if (side==null) {
            for (Direction face:Direction.values()) {
                if ((damage.openNeighbors & (1<<face.ordinal()))!=0)
                    outerQuads(originalModel.getQuads(state,face,random,data,layer),damage.surface,result);
                if (damage.surface!=null && !damage.surface.holes().isEmpty()) {
                    Mesh.walls(damage.solid,damage.surface.holes(),face,result);
                }
            }
        }
        return result;
    }
    private static void outerQuads(List<BakedQuad> source,ClientScars.Surface surface,List<BakedQuad> out) {
        if(surface==null) out.addAll(source);
        else for(var quad:source) Mesh.cutFace(quad,surface,out);
    }
}
