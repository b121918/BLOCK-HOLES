package dev.holetest;

import java.util.UUID;
import com.stevesarmy.entity.SoldierEntity;
import com.stevesarmy.combat.FofCombat;
import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.api.item.builder.GunItemBuilder;
import com.tacz.guns.entity.EntityKineticBullet;
import com.tacz.guns.util.ExplodeUtil;
import com.tacz.guns.util.TacHitResult;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;

@EventBusSubscriber(modid="holes_probe")
public class GrenadeProbe {
    static SoldierEntity ally;
    static boolean done;
    static SoldierEntity aiShooter, aiEnemy;
    static int ticks, shots, blasts;
    static float minimumAllyHealth;
    @SubscribeEvent static void shot(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event) {
        if (aiShooter == null || !(event.getEntity() instanceof EntityKineticBullet bullet) || bullet.getOwner() != aiShooter) return;
        shots++;
        System.out.println("AIGRENADE shot tick=" + ticks + " ammo=" + bullet.getAmmoId());
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) static void damage(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post event) {
        if (aiShooter != null && (event.getEntity() == ally || event.getEntity() == aiEnemy))
            System.out.println("AIGRENADE damage ally=" + (event.getEntity()==ally) + " cause=" + event.getSource() + " direct=" + event.getSource().getDirectEntity() + " by=" + event.getSource().getEntity() + " hp=" + event.getEntity().getHealth());
    }
    @SubscribeEvent static void live(ServerTickEvent.Post event) {
        if (!Boolean.getBoolean("holes.grenadeAI")) return;
        var w=event.getServer().overworld();
        if (++ticks == 1) {
            var owner=UUID.randomUUID();
            for(int x=0;x<12;x++) for(int z=0;z<26;z++)
                w.setBlockAndUpdate(new net.minecraft.core.BlockPos(x,304,z),net.minecraft.world.level.block.Blocks.OBSIDIAN.defaultBlockState());
            aiShooter=spawn(w,"grenadier",owner,3);
            aiEnemy=spawn(w,"enemy_soldier",null,18);
            ally=spawn(w,"soldier",owner,18);
            ally.moveTo(6.5,305,18.5);
            minimumAllyHealth=ally.getHealth();
            var gun=GunItemBuilder.create().setId(ResourceLocation.fromNamespaceAndPath("tacz","m320")).setAmmoCount(1).setAmmoInBarrel(true).build(w.registryAccess());
            aiShooter.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND,gun);
            aiShooter.getSoldierInventory().setItem(com.stevesarmy.inventory.SoldierInventory.SLOT_MAIN_HAND,gun);
            aiShooter.setSquadMode(com.stevesarmy.squad.SquadMode.HOLD);
            aiShooter.setNoAi(false);
        }
        minimumAllyHealth=Math.min(ally.getHealth(),minimumAllyHealth);
        if (ticks == 660) {
            System.out.println("AIGRENADE final shots=" + shots + " blasts=" + blasts + " allyMin=" + minimumAllyHealth + " allyFinal=" + ally.getHealth() + " enemyFinal=" + aiEnemy.getHealth() + " gate=" + aiShooter.getEngagementTelemetry().getGateReason());
            ally.discard();aiEnemy.discard();aiShooter.discard();
            event.getServer().halt(false);
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) static void audit(ExplosionEvent.Detonate event) {
        if (aiShooter != null && event.getExplosion().getIndirectSourceEntity() == aiShooter) {
            blasts++;
            System.out.println("AIGRENADE blast tick=" + ticks + " distanceToAlly=" + event.getExplosion().center().distanceTo(ally.position()) + " includesAlly=" + event.getAffectedEntities().contains(ally));
        }
        if(ally!=null) System.out.println("FFTEST explosion="+event.getExplosion().getClass()+" direct="+event.getExplosion().getDirectSourceEntity()+" indirect="+event.getExplosion().getIndirectSourceEntity()+" allyInList="+event.getAffectedEntities().contains(ally));
    }
    @SubscribeEvent static void run(ServerTickEvent.Post event) throws Exception {
        if(!Boolean.getBoolean("holes.grenade")||done) return;
        done=true;
        var w=event.getServer().overworld(); var owner=UUID.randomUUID();
        var gunId=ResourceLocation.fromNamespaceAndPath("tacz","m320");
        var gun=GunItemBuilder.create().setId(gunId).setAmmoCount(1).build(w.registryAccess());
        var data=TimelessAPI.getCommonGunIndex(gunId).orElseThrow().getGunData();
        for(boolean impact:new boolean[]{false,true}){
            var shooter=spawn(w,"grenadier",owner,9);
            ally=spawn(w,"soldier",owner,10);
            var enemy=spawn(w,"enemy_soldier",null,11);
            shooter.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND,gun.copy());
            var bullet=new EntityKineticBullet(w,shooter,gun,data.getAmmoId(),gunId,false,data,data.getBulletData());
            var at=ally.position().add(0,0.8,0);
            bullet.setPos(at);bullet.setDeltaMovement(0,0,1);
            System.out.println("FFTEST impact="+impact+" ammo="+bullet.getAmmoId()+" friendly="+FofCombat.protectedFromFriendlyFire(shooter,ally)+" before="+ally.getHealth()+" enemyBefore="+enemy.getHealth());
            if(impact){
                var hit=new TacHitResult(new EntityKineticBullet.EntityResult(ally,at,false));
                var method=EntityKineticBullet.class.getDeclaredMethod("onHitEntity",TacHitResult.class,Vec3.class,Vec3.class);
                method.setAccessible(true);method.invoke(bullet,hit,at.subtract(0,0,1),at.add(0,0,1));
            }else{
                ExplodeUtil.createExplosion(shooter,bullet,50,6,true,false,at);
            }
            System.out.println("FFTEST after="+ally.getHealth()+" enemyAfter="+enemy.getHealth()+" velocity="+ally.getDeltaMovement()+" shooterAfter="+shooter.getHealth()+" shooterVelocity="+shooter.getDeltaMovement());
            ally.discard();enemy.discard();shooter.discard();bullet.discard();ally=null;
        }
        event.getServer().halt(false);
    }
    static SoldierEntity spawn(ServerLevel w,String id,UUID owner,int z){
        var s=(SoldierEntity)BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("steves_army",id)).create(w);
        if(owner!=null)s.setOwnerUUID(owner);
        s.moveTo(4.5,305,z+.5,0,0);s.setNoAi(true);w.addFreshEntity(s);return s;
    }
}
