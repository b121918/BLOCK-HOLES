package dev.holetest;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.minecraft.client.*;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.client.model.data.ModelData;
@EventBusSubscriber(modid="holes_probe",value=Dist.CLIENT)
public class ClientProbe {
    static int ticks;
    static long previousFrame;
    static final java.util.List<Long> frames=new java.util.ArrayList<>();
    @SubscribeEvent static void frame(net.neoforged.neoforge.client.event.RenderFrameEvent.Pre e) {
        if(ticks<370 || ticks>=510) return;
        long now=System.nanoTime();
        if(previousFrame!=0) frames.add(now-previousFrame);
        previousFrame=now;
    }
    static final java.util.concurrent.atomic.AtomicInteger burstPackets=new java.util.concurrent.atomic.AtomicInteger();
    @SubscribeEvent static void sound(net.neoforged.neoforge.client.event.sound.PlaySoundEvent e) {
        var sound=e.getSound();
        if(sound!=null && sound.getLocation().getNamespace().equals("tacztweaks") && sound.getLocation().getPath().startsWith("blocks.")) {
            System.out.println("IMPACTTEST sound="+sound.getLocation()+" tick="+ticks);
        }
    }
    @SubscribeEvent static void render(ClientTickEvent.Post e) throws Exception {
        var mc=Minecraft.getInstance();
        if(mc.level==null||mc.player==null || mc.player.getY()<195)return;
        mc.options.hideGui=true;
        if(ticks==0) {
            var channel=mc.getConnection().getConnection().channel();
            channel.pipeline().addBefore("packet_handler","probe_impact_particles",new io.netty.channel.ChannelInboundHandlerAdapter() {
                @Override public void channelRead(io.netty.channel.ChannelHandlerContext ctx,Object msg) throws Exception {
                    if(msg instanceof net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket payload
                        && payload.payload() instanceof dev.perforation.ScarPacket scar && scar.pos().equals(new BlockPos(9,202,10))
                        && (!scar.marks().isEmpty() || scar.mask().length!=0)) burstPackets.incrementAndGet();
                    if(msg instanceof net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket p) {
                        var type=net.minecraft.core.registries.BuiltInRegistries.PARTICLE_TYPE.getKey(p.getParticle().getType());
                        if(type.getNamespace().equals("immersive_ballistic")) System.out.println("IMPACTTEST particle="+type+" tick="+ticks);
                    }
                    super.channelRead(ctx,msg);
                }
            });
        }
        ++ticks;
        if(ticks==40 && Boolean.getBoolean("holes.sectionCheck")) {
            checkSectionCounts();
            mc.stop();
            return;
        }
        if(ticks==540 && !frames.isEmpty()) {
            frames.sort(Long::compare);
            System.out.println("PERFTEST frameCount="+frames.size()+" p95IntervalNs="+frames.get((int)Math.ceil(frames.size()*.95)-1));
        }
        if(ticks==550) checkSectionCounts();
        if(ticks==235 || ticks==750) {
            var p=new BlockPos(16,202,10);
            var state=mc.level.getBlockState(p);
            var model=mc.getBlockRenderer().getBlockModel(state);
            var data=model.getModelData(mc.level,p,state,ModelData.EMPTY);
            boolean extra=model.getQuads(state,null,RandomSource.create(0),data,null).stream()
                .anyMatch(q -> q.getDirection()==net.minecraft.core.Direction.WEST);
            if(extra!=(ticks==235)) throw new AssertionError("section boundary face tick="+ticks);
            System.out.println("PERFTEST boundary tick="+ticks+" westFace="+extra);
        }
        if(ticks==330) {
            System.out.println("PERFTEST burstPackets="+burstPackets.get());
            var state=net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
            var model=mc.getBlockRenderer().getBlockModel(state);
            var positions=new BlockPos[4096];
            for(int i=0;i<positions.length;i++) positions[i]=new BlockPos(32+(i&15),192+(i>>8),i>>4&15);
            var samples=new long[11];
            for(int r=0;r<samples.length;r++) {
                long start=System.nanoTime();
                for(var p:positions)
                    if(model.getModelData(mc.level,p,state,ModelData.EMPTY)!=ModelData.EMPTY) throw new AssertionError("unexpected far scar");
                samples[r]=System.nanoTime()-start;
            }
            java.util.Arrays.sort(samples);
            System.out.println("PERFTEST cleanSectionMedianNs="+samples[5]);
        }
        if(ticks==200) {
            mc.player.setPos(13.95,201.02,9.0);
            mc.player.setYRot(-45);mc.player.setXRot(5);
        }
        if(ticks==100 || ticks==180 || ticks==235){
            var pos=new BlockPos(10,202,10);var state=mc.level.getBlockState(pos);
            var decal = new com.tacz.guns.particles.BulletHoleOption(net.minecraft.core.Direction.NORTH,pos,"tacz:9mm","tacz:glock_17","tacz:glock_17");
            var particle = new com.tacz.guns.client.particle.BulletHoleParticle.Provider()
                .createParticle(decal,mc.level,10.51,202.51,10.0,0,0,0);
            if (particle.getRenderType()!=net.minecraft.client.particle.ParticleRenderType.NO_RENDER) throw new AssertionError("TaCZ decal visible");
            System.out.println("SCORCHTEST TaCZ decal hidden");
            var cyan=pos.east(4);
            var cyanState=mc.level.getBlockState(cyan);
            var cyanModel=mc.getBlockRenderer().getBlockModel(cyanState);
            var cyanData=cyanModel.getModelData(mc.level,cyan,cyanState,ModelData.EMPTY);
            var tiles=cyanModel.getQuads(cyanState,net.minecraft.core.Direction.NORTH,RandomSource.create(0),cyanData,
                    net.minecraft.client.renderer.RenderType.solid());
            int minTint=255, untouched=0; float deepest=0;
            for(var tile:tiles) {
                var vertices=tile.getVertices();
                for(int i=0;i<vertices.length;i+=vertices.length/4) {
                    float inset=Float.intBitsToFloat(vertices[i+2]);
                    if(inset<0 || inset>.04f) throw new AssertionError("chip depth "+inset);
                    if(inset>0) {
                        deepest=Math.max(deepest,inset);
                        if(Math.abs(Float.intBitsToFloat(vertices[i])-.515625f)>.18f ||
                           Math.abs(Float.intBitsToFloat(vertices[i+1])-.515625f)>.18f) throw new AssertionError("wide chip");
                    }
                    int tint=vertices[i+3]&255;
                    if(tint==255) untouched++;
                    minTint=Math.min(minTint,tint);
                }
            }
            if(tiles.size()<2 || minTint==255 || untouched==0 || deepest==0) throw new AssertionError("repeated dent tint="+minTint);
            System.out.println("HOLETEST cyan minimum tint="+minTint+" deepest="+deepest);
            var m=mc.getBlockRenderer().getBlockModel(state);
            var data=m.getModelData(mc.level,pos,state,ModelData.EMPTY);
            System.out.println("HOLETEST mesh="+m.getClass()+" north="+m.getQuads(state,net.minecraft.core.Direction.NORTH,RandomSource.create(0),data,null).size()+" internal="+m.getQuads(state,null,RandomSource.create(0),data,null).size());
            try(var img=Screenshot.takeScreenshot(mc.getMainRenderTarget())){img.writeToFile(new java.io.File("holes-"+ticks+".png"));}
        }
        if(ticks==750) {
            for(int x : new int[]{11,14,15}) {
                var pos=new BlockPos(x,202,10);
                var state=mc.level.getBlockState(pos);
                var model=mc.getBlockRenderer().getBlockModel(state);
                var data=model.getModelData(mc.level,pos,state,ModelData.EMPTY);
                var front=model.getQuads(state,net.minecraft.core.Direction.NORTH,RandomSource.create(0),data,null);
                var inside=model.getQuads(state,null,RandomSource.create(0),data,null);
                if(front.size()!=1 || !inside.isEmpty()) throw new AssertionError("client recovery failed at "+pos);
            }
            System.out.println("HOLETEST client wall restored");
            mc.stop();
        }
    }
    static void checkSectionCounts() throws Exception {
        var scars=dev.perforation.client.ClientScars.class;
        java.lang.reflect.Method affected;
        try { affected=scars.getDeclaredMethod("affectsSection",BlockPos.class); }
        catch(NoSuchMethodException baseline) { return; }
        affected.setAccessible(true);
        var edge=new BlockPos(-17,287,-17);
        var second=edge.east();
        var adjacent=java.util.List.of(edge,second,edge.above(),edge.south());
        var mark=new dev.perforation.ScarPacket(edge,new long[]{1},java.util.List.of());
        dev.perforation.client.ClientScars.receive(mark);
        dev.perforation.client.ClientScars.receive(mark);
        for(var pos:adjacent)
            if(!(boolean)affected.invoke(null,pos)) throw new AssertionError("missing edge "+pos);
        if((boolean)affected.invoke(null,edge.above().south())) throw new AssertionError("diagonal incorrectly indexed");
        dev.perforation.client.ClientScars.receive(new dev.perforation.ScarPacket(second,new long[]{1},java.util.List.of()));
        dev.perforation.client.ClientScars.receive(new dev.perforation.ScarPacket(edge,new long[0],java.util.List.of()));
        if(!(boolean)affected.invoke(null,edge) || (boolean)affected.invoke(null,edge.above()))
            throw new AssertionError("shared section count after clear");
        dev.perforation.client.ClientScars.receive(new dev.perforation.ScarPacket(second,new long[0],java.util.List.of()));
        for(var pos:adjacent)
            if((boolean)affected.invoke(null,pos)) throw new AssertionError("stale section "+pos);
        System.out.println("PERFTEST overlapping sections, negative corner, replacement and clear passed");
    }
}
