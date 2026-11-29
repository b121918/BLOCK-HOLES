package qa;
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
class GunTest {
    static BlockPos stone=new BlockPos(10,202,10), back=stone.south(2);
    static int depth(ServerLevel w,BlockPos p) {
        var tag=w.getChunkAt(p).getData(ModHoles.SCARS).serializeNBT(w.registryAccess());
        var cells=BitSet.valueOf(tag.getCompound(Long.toString(p.asLong())).getLongArray("holes"));
        int z=0;for(;z<16 && cells.get(8+16*8+256*z);z++);
        return z;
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
    }
}
