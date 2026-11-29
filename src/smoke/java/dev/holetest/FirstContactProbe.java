package dev.holetest;

import com.stevesarmy.entity.SoldierEntity;
import com.stevesarmy.combat.*;
import com.tacz.guns.api.item.builder.GunItemBuilder;
import com.tacz.guns.entity.EntityKineticBullet;
import dev.perforation.ModHoles;
import java.util.BitSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

@EventBusSubscriber(modid="holes_probe")
public class FirstContactProbe {
    private static SoldierEntity guard, enemy;
    private static int ticks;
    private static boolean fired;
    @SubscribeEvent static void start(ServerStartedEvent event) {
        if(!Boolean.getBoolean("holes.firstContact")) return;
        ServerLevel w=event.getServer().overworld();
        for(var entity:w.getAllEntities()) if(entity.getTags().contains("first_contact_probe")) entity.discard();
        for(int x=0;x<=9;x++) for(int z=1;z<=15;z++) {
            w.setBlockAndUpdate(new BlockPos(x,297,z),(z==3 && x==4 || z>=10 ? Blocks.STONE : Blocks.AIR).defaultBlockState());
            if(z==10) for(int y=298;y<=301;y++) w.setBlockAndUpdate(new BlockPos(x,y,z),Blocks.OBSIDIAN.defaultBlockState());
        }
        guard=mob(w,"soldier",3);
        enemy=mob(w,"enemy_soldier",13);
        enemy.setNoAi(true);
        var gun=GunItemBuilder.create().setId(ResourceLocation.fromNamespaceAndPath("tacz","glock_17"))
            .setAmmoCount(17).setAmmoInBarrel(true).build(w.registryAccess());
        guard.setItemSlot(EquipmentSlot.MAINHAND,gun);
        guard.getSoldierInventory().setItem(com.stevesarmy.inventory.SoldierInventory.SLOT_MAIN_HAND,gun);
        
        guard.setSquadMode(com.stevesarmy.squad.SquadMode.HOLD);
        w.addFreshEntity(guard);
        w.addFreshEntity(enemy);
        BlockPos wall=BlockPos.containing(guard.getX(),guard.getEyeY(),10);
        BitSet hole=new BitSet();
        int y=(int)Math.floor((guard.getEyeY()-wall.getY())*16);
        for(int z=0;z<16;z++) hole.set(8+16*y+256*z);
        var scars=w.getChunkAt(wall).getData(ModHoles.SCARS);
        var saved=scars.serializeNBT(w.registryAccess());
        var entry=new net.minecraft.nbt.CompoundTag();
        entry.putLongArray("holes",hole.toLongArray());
        entry.putLong("recoverAt",w.getGameTime()+600);
        saved.put(Long.toString(wall.asLong()),entry);
        scars.deserializeNBT(w.registryAccess(),saved);
        System.out.println("FIRSTCONTACT start "+guard.getEyePosition()+" to "+enemy.getEyePosition()+" gun="+gun);
    }
    private static SoldierEntity mob(ServerLevel w,String id,int z) {
        var entity=(SoldierEntity)BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("steves_army",id)).create(w);
        entity.addTag("first_contact_probe");
        entity.moveTo(4.53125,298,z+.5,0,0);
        entity.setYHeadRot(0);
        entity.setPersistenceRequired();
        return entity;
    }
    @SubscribeEvent static void shot(EntityJoinLevelEvent e) {
        if(guard!=null && e.getEntity() instanceof EntityKineticBullet b && b.getOwner()==guard && !fired) {
            fired=true;
            System.out.println("FIRSTCONTACT projectile tick="+ticks+" target="+(guard.getCombatGoal().getCurrentTarget()==enemy)+" from="+guard.getEyePosition());
        }
    }
    @SubscribeEvent static void tick(ServerTickEvent.Post e) {
        if(guard==null) return;
        ticks++;
        if(ticks==1 || ticks%40==0) System.out.println("FIRSTCONTACT ticks="+ticks+" sees="+TargetAcquisition.hasLineOfSight(guard,enemy)
            +" exposure="+ExposureCalculator.calculateExposure(guard,enemy)+" aim="+ExposureCalculator.getBestAimPoint(guard,enemy).canShoot()
            +" target="+(guard.getCombatGoal().getCurrentTarget()==enemy)+" gate="+guard.getEngagementTelemetry().getGateReason()+" eye="+guard.getEyePosition()
            +" move="+guard.getMovementController().hasMovingIntent()+" mode="+guard.getMovementController().fireMode()+" crouch="+guard.isLowCrouching()+" gun="+GunIntegration.hasGun(guard)+" draw="+GunIntegration.isDrawing(guard)+" enemy="+enemy.getEyePosition());
        if(fired || ticks>=340) {
            System.out.println("FIRSTCONTACT done fired="+fired);
            guard.discard();enemy.discard();guard=null;
            if(!Boolean.getBoolean("holes.sectionCheck")) e.getServer().halt(false);
        }
    }
}
