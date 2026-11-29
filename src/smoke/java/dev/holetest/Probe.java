package dev.holetest;
import com.tacz.guns.entity.EntityKineticBullet;
import dev.perforation.ModHoles;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.*;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
@Mod("holes_probe")
@EventBusSubscriber(modid="holes_probe")
public class Probe {
    static BlockPos stone=new BlockPos(10,202,10), back=stone.south(2);
    static int depth(ServerLevel w,BlockPos p) {
        var tag=w.getChunkAt(p).getData(ModHoles.SCARS).serializeNBT(w.registryAccess());
        var cells=BitSet.valueOf(tag.getCompound(Long.toString(p.asLong())).getLongArray("holes"));
        int z=0;for(;z<16 && cells.get(8+16*8+256*z);z++);
        return z;
    }
    static int liveTicks;
    static long tickStarted;
    static final long[] loadTicks=new long[160];
    @SubscribeEvent static void timeTick(ServerTickEvent.Pre e) {
        tickStarted=System.nanoTime();
    }
    @SubscribeEvent static void live(ServerTickEvent.Post e) throws Exception {
        if(e.getServer().getPlayerCount()==0) return;
        ++liveTicks;
        if(liveTicks==280) {
            var w=e.getServer().overworld();
            var target=stone.west();
            w.setBlockAndUpdate(target,Blocks.AIR.defaultBlockState());
            w.setBlockAndUpdate(target,Blocks.STONE.defaultBlockState());
        }
        if(liveTicks==300) {
            var w=e.getServer().overworld();
            long start=System.nanoTime();
            for(int i=0;i<12;i++) shot(w,9.515625,"9mm");
            System.out.println("PERFTEST burstNs="+(System.nanoTime()-start));
        }
        if(liveTicks==359) {
            var p=e.getServer().getPlayerList().getPlayers().getFirst();
            p.teleportTo(p.serverLevel(),18.5,200.95,6.5,0,0);
        }
        if(liveTicks>=360 && liveTicks<520) {
            var w=e.getServer().overworld();
            int x=17+((liveTicks-360)/8)%4;
            if(liveTicks%8==0) {
                var target=new BlockPos(x,202,10);
                w.setBlockAndUpdate(target,Blocks.AIR.defaultBlockState());
                w.setBlockAndUpdate(target,Blocks.STONE.defaultBlockState());
            }
            for(int i=0;i<8;i++) shot(w,x+(i+.5)/8,"9mm");
            loadTicks[liveTicks-360]=System.nanoTime()-tickStarted;
        }
        if(liveTicks==520) {
            Arrays.sort(loadTicks);
            System.out.println("PERFTEST 160 loaded server ticks medianNs="+loadTicks[79]+" p95Ns="+loadTicks[151]);
        }
        if(liveTicks==610 || liveTicks==730) {
            var level=e.getServer().overworld();
            var scars=level.getChunkAt(stone).getData(ModHoles.SCARS).serializeNBT(level.registryAccess());
            if(scars.contains(Long.toString(stone.asLong())) || scars.contains(Long.toString(stone.east(4).asLong())) ||
                    scars.contains(Long.toString(stone.east(5).asLong())) ||
                    scars.contains(Long.toString(stone.east().asLong()))!=(liveTicks==610))
                throw new AssertionError("independent recovery at "+liveTicks);
            if(!level.getBlockState(stone.east(2)).is(Blocks.STONE) ||
                    !level.getBlockState(stone.east(3)).is(Blocks.GOLD_BLOCK))
                throw new AssertionError("fully removed or replaced block recovery");
            System.out.println("HOLETEST independent recovery tick="+liveTicks+" and full block restored, replacement kept");
        }
        if(liveTicks >= 60 && liveTicks <= 120 && liveTicks % 20 == 0) {
            var w=e.getServer().overworld();
            shot(w,11.515625,"9mm");
            System.out.println("HOLETEST live shot tick="+liveTicks+" depth="+depth(w,stone.east()));
        }
    }
    static void shot(ServerLevel w,double x,String ammo) throws Exception {
        var b=new EntityKineticBullet(EntityKineticBullet.TYPE,w);
        var field=EntityKineticBullet.class.getDeclaredField("ammoId");field.setAccessible(true);field.set(b,ResourceLocation.fromNamespaceAndPath("tacz",ammo));
        b.setPos(x,202.515625,8.5); b.setDeltaMovement(0,0,6);
        var start=EntityKineticBullet.class.getDeclaredField("startPos");
        start.setAccessible(true); start.set(b,b.position());
        var gun=EntityKineticBullet.class.getDeclaredField("gunId");
        gun.setAccessible(true); gun.set(b,ResourceLocation.fromNamespaceAndPath("tacz",ammo.equals("50bmg")?"m95":"glock_17"));
        var distances=EntityKineticBullet.class.getDeclaredField("distanceAmount");
        distances.setAccessible(true); distances.set(b, 100f);
        var damage=EntityKineticBullet.class.getDeclaredField("damageAmount");
        damage.setAccessible(true); damage.set(b,new LinkedList<>(List.of(
            new com.tacz.guns.resource.pojo.data.gun.ExtraDamage.DistanceDamagePair(100f,ammo.equals("50bmg")?75f:7f))));
        var trace=EntityKineticBullet.class.getDeclaredMethod("onBulletTick"); trace.setAccessible(true); trace.invoke(b);
    }
    @SubscribeEvent static void start(ServerStartedEvent e) throws Exception {
        var w=e.getServer().overworld(); w.setChunkForced(0,0,true);
        System.out.println("HOLETEST savedDepth="+depth(w,stone));
        var second=stone.east();
        var saved=w.getChunkAt(second).getData(ModHoles.SCARS).serializeNBT(w.registryAccess());
        System.out.println("HOLETEST saved partial="+saved.getCompound(Long.toString(second.asLong())).getCompound("panels"));
        setup(w);
    }
    static void setup(ServerLevel w) throws Exception {
        var second=stone.east();
        for(var p:List.of(stone,back,second,second.south(),second.south(2),second.south(3))) {
            w.setBlockAndUpdate(p,Blocks.AIR.defaultBlockState());w.setBlockAndUpdate(p,Blocks.STONE.defaultBlockState());
        }
        shot(w,10.15,"9mm");
        int shots=0;
        while(depth(w,stone)==0 && shots<40) {shot(w,10.515625,"9mm");shots++;}
        if(shots!=14 || depth(w,stone)!=16 || depth(w,back)!=0) throw new AssertionError("ordinary shots="+shots);
        System.out.println("HOLETEST ordinary shots="+shots+" depth="+depth(w,stone));
        shot(w,11.515625,"50bmg");
        for(int i=0;i<4;i++) if(depth(w,second.south(i))!=16) throw new AssertionError("large failed at "+i);
        System.out.println("HOLETEST large passed four stone blocks");
        w.setBlockAndUpdate(second,Blocks.AIR.defaultBlockState());w.setBlockAndUpdate(second,Blocks.STONE.defaultBlockState());
        if(depth(w,second)!=0) throw new AssertionError("replacement");
        System.out.println("HOLETEST replaced depth="+depth(w,second));
        w.setBlockAndUpdate(back,Blocks.LIME_CONCRETE.defaultBlockState());
        var cyan=stone.east(4);
        w.setBlockAndUpdate(stone.east(6),Blocks.STONE.defaultBlockState());
        for(var p:List.of(cyan,cyan.east())) {
            w.setBlockAndUpdate(p,Blocks.AIR.defaultBlockState());
            w.setBlockAndUpdate(p,Blocks.CYAN_CONCRETE.defaultBlockState());
            w.setBlockAndUpdate(p.south(2),Blocks.AIR.defaultBlockState());
        }
        for(int i=0;i<16;i++) shot(w,14.515625,"9mm");
        for(int i=0;i<64;i++) shot(w,15.515625,"9mm");
        if(depth(w,cyan)!=0 || depth(w,cyan.east())!=16) throw new AssertionError("cyan wall depths");
        checkArmySight(w,cyan);
        System.out.println("HOLETEST cyan 16 shots stopped, 64 shots open");
        w.setBlockAndUpdate(cyan.east().south(2),Blocks.LIME_CONCRETE.defaultBlockState());
        // Use a saved nearly hollow block so the final hit exercises actual full destruction.
        for (int i=2;i<=3;i++) {
            var pos=stone.east(i);
            w.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
            var scars=w.getChunkAt(pos).getData(ModHoles.SCARS);
            var saved=scars.serializeNBT(w.registryAccess());
            var mask=new BitSet(4096);
            mask.set(0,4096);
            mask.clear(8+16*8);
            saved.putLongArray(Long.toString(pos.asLong()),mask.toLongArray());
            scars.deserializeNBT(w.registryAccess(),saved);
            shot(w,pos.getX()+.515625,"50bmg");
            if(!w.getBlockState(pos).isAir()) throw new AssertionError("last cell not destroyed");
        }
        w.setBlockAndUpdate(stone.east(3),Blocks.GOLD_BLOCK.defaultBlockState());
        w.setDayTime(6000);
    }
    static void checkArmySight(ServerLevel level,BlockPos wall) throws Exception {
        var soldier=(com.stevesarmy.entity.SoldierEntity)net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
            .get(ResourceLocation.fromNamespaceAndPath("steves_army","soldier")).create(level);
        var center=net.minecraft.world.phys.Vec3.atLowerCornerOf(wall).add(.515625,.515625,0);
        var from=center.add(0,0,-1); var to=center.add(0,0,1.8);
        if(com.stevesarmy.combat.VisibilityRay.traceFresh(level,from,to,soldier).hasContact()) throw new AssertionError("sees solid");
        var through=from.add(1,0,0);
        if(!com.stevesarmy.combat.VisibilityRay.traceFresh(level,through,to.add(1,0,0),soldier).hasContact() ||
           !com.stevesarmy.combat.VisibilityRay.traceContactOnly(level,through,to.add(1,0,0),soldier).hasContact() ||
           !com.stevesarmy.combat.VisibilityRay.hasFreshFiringLane(level,through,to.add(1,0,0),soldier) ||
           com.stevesarmy.combat.VisibilityRay.hasFreshFiringLane(level,through.add(.3,0,0),to.add(1.3,0,0),soldier))
            throw new AssertionError("soldier hole alignment");
        var goal=new com.stevesarmy.entity.ai.SoldierCombatGoal(soldier);
        var gate=Arrays.stream(goal.getClass().getDeclaredMethods()).filter(m->m.getName().contains("holes$finalShot")).findFirst().orElseThrow();
        gate.setAccessible(true);
        if((boolean)gate.invoke(goal,from,to,soldier)) throw new AssertionError("unreported target behind wall");
        soldier.setPos(from.x,from.y-soldier.getEyeHeight(),from.z);
        var lookup=goal.getClass().getDeclaredMethod("getSquadIntel");
        lookup.setAccessible(true);
        var intel=(com.stevesarmy.squad.SquadThreatIntel)lookup.invoke(goal);
        var candidate=net.minecraft.world.entity.EntityType.ZOMBIE.create(level);
        candidate.setPos(to.x,to.y-candidate.getEyeHeight(),to.z);
        var select=goal.getClass().getDeclaredMethod("shouldSuppressTarget");
        select.setAccessible(true);
        if((boolean)select.invoke(goal)) throw new AssertionError("empty solo memory selected a target");
        intel.reportThreat(soldier.getUUID(),candidate,candidate.blockPosition(),to,to,1f);
        if(!(boolean)select.invoke(goal)) throw new AssertionError("solo did not select remembered contact");
        var known=goal.getClass().getDeclaredField("suppressionTargetUUID");
        known.setAccessible(true);known.set(goal,UUID.randomUUID());
        if(!(boolean)gate.invoke(goal,from,to,soldier)) throw new AssertionError("known target behind concrete");
        for(var hard:List.of(Blocks.OBSIDIAN,Blocks.NETHERITE_BLOCK,Blocks.BEDROCK)){
            level.setBlockAndUpdate(wall.south(),hard.defaultBlockState());
            if((boolean)gate.invoke(goal,from,to.add(0,0,1),soldier)) throw new AssertionError("fired at "+hard);
        }
        level.setBlockAndUpdate(wall.south(),Blocks.AIR.defaultBlockState());
        System.out.println("HOLETEST soldier open hole, off-axis, contact memory, concrete, obsidian, netherite and bedrock passed");
    }
    @SubscribeEvent static void login(PlayerEvent.PlayerLoggedInEvent e) throws Exception {
        if(e.getEntity() instanceof ServerPlayer p) {
            setup(p.serverLevel());
            p.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
            p.teleportTo(p.serverLevel(),15.0,200.895625,8.85,0,0);
        }
    }
}
