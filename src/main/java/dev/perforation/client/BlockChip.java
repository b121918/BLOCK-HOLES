package dev.perforation.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.perforation.ModHoles;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.TerrainParticle;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

@EventBusSubscriber(modid=ModHoles.ID,value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class BlockChip extends TerrainParticle {
    private static final int[][] FACES = {{0,4,6,2},{1,3,7,5},{0,1,5,4},{2,6,7,3},{0,2,3,1},{4,5,7,6}};
    private final float size, spin;
    private final Quaternionf orientation = new Quaternionf();
    private final Vector3f[] corners = new Vector3f[8];
    private float angle, previous;
    private BlockChip(BlockParticleOption material,ClientLevel world,double x,double y,double z,double dx,double dy,double dz) {
        super(world,x,y,z,dx,dy,dz,material.getState());
        xd=dx; yd=dy; zd=dz;
        size=.018f+random.nextFloat()*.022f;
        spin=(random.nextFloat()-.5f)*.8f;
        for (int i=0; i<corners.length; i++) corners[i]=new Vector3f();
        lifetime=22+random.nextInt(12);
        setSize(size*2,size*2);
    }
    @SubscribeEvent static void register(RegisterParticleProvidersEvent event) {
        event.registerSpecial(ModHoles.CHIP.get(),BlockChip::new);
    }
    @Override public void tick() {
        previous=angle;
        if(!onGround) angle+=spin;
        super.tick();
    }
    @Override public void render(VertexConsumer vertices,Camera camera,float partial) {
        Vec3 eye=camera.getPosition();
        float cx=(float)(Mth.lerp(partial,xo,x)-eye.x), cy=(float)(Mth.lerp(partial,yo,y)-eye.y), cz=(float)(Mth.lerp(partial,zo,z)-eye.z);
        float rotation=Mth.lerp(partial,previous,angle);
        orientation.rotationXYZ(rotation,.65f*rotation,.35f*rotation);
        float scale=size*Math.min(1,(lifetime-age+1)/5f);
        for (int i=0; i<corners.length; i++) {
            corners[i].set((i&1)==0?-scale:scale, (i&2)==0?-scale*.7f:scale*.7f, (i&4)==0?-scale:scale).rotate(orientation);
        }
        int light=getLightColor(partial);
        for(int face=0;face<6;face++) {
            float shade=face<2?.85f:face==2?.65f:face==3?1f:.78f;
            for(int k=0;k<4;k++) {
                int corner=FACES[face][k];
                var p=corners[corner];
                vertices.addVertex(cx+p.x,cy+p.y,cz+p.z).setUv(k<2?getU0():getU1(),k==0||k==3?getV0():getV1())
                    .setColor(rCol*shade,gCol*shade,bCol*shade,alpha).setLight(light);
            }
        }
    }
}
