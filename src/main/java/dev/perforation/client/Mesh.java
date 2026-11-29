package dev.perforation.client;

import java.util.*;
import net.minecraft.core.Direction;
import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.renderer.block.model.*;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BlockModelRotation;
import org.joml.Vector3f;
import dev.perforation.Grid;
import dev.perforation.Scuff;

final class Mesh {
    private static final ResourceLocation INNER_WALL =
            ResourceLocation.fromNamespaceAndPath(dev.perforation.ModHoles.ID, "block/hole_interior");
    private static final int N=Grid.N;
    private static final FaceBakery BAKER=new FaceBakery();
    private interface Rect { void take(int u,int v,int w,int h); }
    // Merge adjacent surface cells before baking. A hole in a large flat face usually needs only a few quads.
    private static void rectangles(boolean[][] cells,Rect emit) {
        for(int v=0;v<cells.length;v++) for(int u=0;u<cells[v].length;u++) {
            if(!cells[v][u]) continue;
            int w=1,h=1;
            while(u+w<cells[v].length && cells[v][u+w]) w++;
            rows: while(v+h<cells.length) {
                for(int i=0;i<w;i++) if(!cells[v+h][u+i]) break rows;
                h++;
            }
            for(int j=0;j<h;j++) Arrays.fill(cells[v+j],u,u+w,false);
            emit.take(u,v,w,h);
        }
    }
    private static float component(int[] d,int stride,int vertex,int k) {return Float.intBitsToFloat(d[vertex*stride+k]);}
    private static float interp(int[] d,int stride,int k,float u,float v) {
        float a=component(d,stride,0,k), b=component(d,stride,1,k), c=component(d,stride,2,k), e=component(d,stride,3,k);
        return (1-v)*((1-u)*a+u*b)+v*((1-u)*e+u*c);
    }
    private static int steps(int[] d,int s,int to) {
        float max=0;
        for(int k=0;k<3;k++) max=Math.max(max,Math.abs(component(d,s,to,k)-component(d,s,0,k)));
        return Math.clamp(Math.round(max*N),1,N);
    }
    static void cutFace(BakedQuad quad, ClientScars.Surface surface, List<BakedQuad> out) {
        int[] src=quad.getVertices();
        int stride=src.length/4, width=steps(src,stride,1), height=steps(src,stride,3);
        Direction side=quad.getDirection();
        int face=Scuff.face(side);
        var marks=surface.marks().stream().filter(m -> m.face()==face).toList();
        if (marks.isEmpty() && surface.holes().isEmpty()) {out.add(quad); return;}
        boolean[][] open=new boolean[height][width];
        for(int v=0;v<height;v++) for(int u=0;u<width;u++) {
            float fu=(u+.5f)/width, fv=(v+.5f)/height;
            float x=interp(src,stride,0,fu,fv), y=interp(src,stride,1,fu,fv), z=interp(src,stride,2,fu,fv);
            open[v][u]=Grid.occupied(surface.holes(),(int)Math.floor(x*N-side.getStepX()*.001),
                    (int)Math.floor(y*N-side.getStepY()*.001),(int)Math.floor(z*N-side.getStepZ()*.001));
        }
        // Sample only the small connected chips. Shared corner heights keep adjacent facets joined.
        int cols=width*2, rows=height*2;
        float[][] depth=new float[rows+1][cols+1];
        if (!marks.isEmpty()) {
            for(int j=1;j<rows;j++) for(int i=1;i<cols;i++) {
                // Keep the existing tunnel and the edges of this model quad watertight.
                if(open[j/2][i/2] || open[(j-1)/2][i/2] || open[j/2][(i-1)/2] || open[(j-1)/2][(i-1)/2]) continue;
                float u=(float)i/cols, v=(float)j/rows;
                float x=interp(src,stride,0,u,v), y=interp(src,stride,1,u,v), z=interp(src,stride,2,u,v);
                depth[j][i]=chipDepth(marks,face,surface.seed(),face/2==0?y:x,face/2==2?y:z);
            }
        }
        boolean[][] plain=new boolean[rows][cols];
        int pristine=0;
        for(int j=0;j<rows;j++) for(int i=0;i<cols;i++) {
            if(open[j/2][i/2]) continue;
            float a=depth[j][i], b=depth[j][i+1], c=depth[j+1][i+1], d=depth[j+1][i];
            if(a+b+c+d==0) {plain[j][i]=true;pristine++;continue;}
            bake(quad,(float)i/cols,(float)j/rows,(float)(i+1)/cols,(float)(j+1)/rows,
                    new float[]{a,b,c,d},out);
        }
        if(pristine==rows*cols) {out.add(quad);return;}
        rectangles(plain,(u,v,w,h)->bake(quad,(float)u/cols,(float)v/rows,
                (float)(u+w)/cols,(float)(v+h)/rows,null,out));
    }

    private static float chipDepth(List<Scuff> marks,int face,int seed,float u,float v) {
        float deepest=0;
        int grain=it.unimi.dsi.fastutil.HashCommon.murmurHash3(seed ^ Math.round(u*32)*73856093 ^ Math.round(v*32)*19349663);
        for(Scuff mark:marks) {
            float dx=u-(mark.u()+1)*.5f, dy=v-(mark.v()+1)*.5f;
            float radius=.022f+.35f*mark.r();
            if(Math.abs(dx)>radius*1.6f || Math.abs(dy)>radius*1.6f) continue;
            int direction=it.unimi.dsi.fastutil.HashCommon.murmurHash3(seed ^ face ^ Math.round(mark.u()*8)*31 ^ Math.round(mark.v()*8)*127);
            if((direction&1)!=0) {float swap=dx;dx=dy;dy=swap;}
            if((direction&2)!=0) dx=-dx;
            if((direction&4)!=0) dy=-dy;
            // A long chipped lip on one side and a shorter, steeper edge on the other.
            float along=dx*(dx>0?.70f:1.16f);
            float across=(dy-.26f*dx)*1.27f;
            float distance=Math.max(Math.abs(along),Math.abs(across))+.30f*Math.min(Math.abs(along),Math.abs(across));
            float edge=radius*(.88f+.23f*((grain>>>24)/255f));
            if(distance>=edge) continue;
            float level=distance<edge*.43f ? 1f : .47f;
            deepest=Math.max(deepest,level*(.005f+.12f*mark.r())*mark.depth());
        }
        return deepest;
    }

    private static Vector3f point(int[] data,int stride,int index) {
        return new Vector3f(component(data,stride,index,0),component(data,stride,index,1),component(data,stride,index,2));
    }

    private static void bake(BakedQuad quad,float u0,float v0,float u1,float v1,
                             float[] depths,List<BakedQuad> out) {
        int[] src=quad.getVertices(), dst=src.clone();
        int stride=src.length/4;
        Direction side=quad.getDirection();
        for(int i=0;i<4;i++) {
            float a=i==1||i==2?u1:u0, b=i>=2?v1:v0;
            int offset=i*stride;
            float depth=depths==null?0:depths[i];
            dst[offset]=Float.floatToRawIntBits(interp(src,stride,0,a,b)-side.getStepX()*depth);
            dst[offset+1]=Float.floatToRawIntBits(interp(src,stride,1,a,b)-side.getStepY()*depth);
            dst[offset+2]=Float.floatToRawIntBits(interp(src,stride,2,a,b)-side.getStepZ()*depth);
            dst[offset+4]=Float.floatToRawIntBits(interp(src,stride,4,a,b));
            dst[offset+5]=Float.floatToRawIntBits(interp(src,stride,5,a,b));
        }
        if(depths!=null) {
            Vector3f normal=point(dst,stride,2).sub(point(dst,stride,0)).cross(point(dst,stride,3).sub(point(dst,stride,1))).normalize();
            if(normal.dot(side.getStepX(),side.getStepY(),side.getStepZ())<0) normal.negate();
            int packed=(Math.round(normal.x*127)&255) | (Math.round(normal.y*127)&255)<<8 | (Math.round(normal.z*127)&255)<<16;
            float depth=(depths[0]+depths[1]+depths[2]+depths[3])*.25f;
            float light=Math.clamp(.99f-2.2f*depth+.25f*(normal.y-side.getStepY())-.11f*(normal.x-side.getStepX()),.74f,1.08f);
            for(int i=0;i<4;i++) {
                int offset=i*stride, rgba=dst[offset+3];
                // Fade the dark rub mark to zero where the chip meets the intact surface.
                float residue=Math.min(.14f,4f*depths[i]);
                float shade=light*(1-residue);
                int r=Math.min(255,Math.round((rgba&255)*shade));
                int g=Math.min(255,Math.round((rgba>>>8&255)*shade));
                int b=Math.min(255,Math.round((rgba>>>16&255)*shade));
                dst[offset+3]=(rgba&0xff000000)|r|g<<8|b<<16;
                dst[offset+7]=(dst[offset+7]&0xff000000)|packed;
            }
        }
        out.add(new BakedQuad(dst,quad.getTintIndex(),side,quad.getSprite(),quad.isShade(),quad.hasAmbientOcclusion()));
    }

    static void walls(BitSet solid,BitSet holes,Direction f,List<BakedQuad> out) {
        var sprite=Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(INNER_WALL);
        boolean[][][] planes=new boolean[N+1][][];
        for(int i=holes.nextSetBit(0);i>=0;i=holes.nextSetBit(i+1)) {
            int x=(i&15)-f.getStepX(), y=(i>>4&15)-f.getStepY(), z=(i>>8)-f.getStepZ();
            if(!Grid.occupied(solid,x,y,z)||holes.get(Grid.index(x,y,z))) continue;
            int plane=f.getAxis().choose(x,y,z)+(f.getAxisDirection()==Direction.AxisDirection.POSITIVE?1:0);
            int u=f.getAxis()==Direction.Axis.X?z:x, v=f.getAxis()==Direction.Axis.Y?z:y;
            if(planes[plane]==null) planes[plane]=new boolean[N][N];
            planes[plane][v][u]=true;
        }
        for(int p=0;p<=N;p++) {
            if(planes[p]==null) continue;
            final int plane=p;
            rectangles(planes[p],(u,v,w,h)->{
                Vector3f lo,hi;
                switch(f.getAxis()) {
                    case X -> {lo=new Vector3f(plane,v,u);hi=new Vector3f(plane,v+h,u+w);}
                    case Y -> {lo=new Vector3f(u,plane,v);hi=new Vector3f(u+w,plane,v+h);}
                    default -> {lo=new Vector3f(u,v,plane);hi=new Vector3f(u+w,v+h,plane);}
                }
                var face=new BlockElementFace(null,-1,"",new BlockFaceUV(new float[]{u,v,u+w,v+h},0));
                out.add(BAKER.bakeQuad(lo,hi,face,sprite,f,BlockModelRotation.X0_Y0,null,true));
            });
        }
    }
}
