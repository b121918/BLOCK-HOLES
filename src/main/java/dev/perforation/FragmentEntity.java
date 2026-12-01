package dev.perforation;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.BitSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3d;
import org.joml.Quaterniond;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3d;

public final class FragmentEntity extends Entity implements com.tacz.guns.api.entity.ITargetEntity {
   private static final EntityDataAccessor<CompoundTag> GEOMETRY = SynchedEntityData.defineId(FragmentEntity.class, EntityDataSerializers.COMPOUND_TAG);
   private static final EntityDataAccessor<Quaternionf> ROTATION = SynchedEntityData.defineId(FragmentEntity.class, EntityDataSerializers.QUATERNION);
   private static final EntityDataAccessor<Long> UNTIL = SynchedEntityData.defineId(FragmentEntity.class, EntityDataSerializers.LONG);
   private BlockPos origin = BlockPos.ZERO;
   private BlockState material;
   private BitSet cells = new BitSet();
   private List<Scuff> marks = List.of();
   private BlockScar source;
   private FragmentBody body;
   private AABB localBounds;
   private double damage;
   private double toughness;
   private static final BitSet EMPTY = new BitSet();

   public FragmentEntity(EntityType<? extends FragmentEntity> type, Level level) {
      super(type, level);
   }

   static void release(ServerLevel level, BlockPos origin, BlockScar scar, BitSet cells) {
      long age = level.getGameTime() - scar.shotTick;
      Vec3 impulse = age >= 0L && age <= 5L ? scar.shotImpulse : Vec3.ZERO;
      if (cells.cardinality() < 256) {
         HolesNetwork.sendToChunk(level.getChunkAt(origin), new ChipFlight(origin, cells.toLongArray(), impulse));
      } else {
         FragmentEntity entity = new FragmentEntity(ModHoles.FRAGMENT.get(), level);
         CompoundTag tag = new CompoundTag();
         BlockState material = level.getBlockState(origin);
         tag.putLong("origin", origin.asLong());
         tag.putInt("block", Block.getId(material));
         tag.putLongArray("cells", cells.toLongArray());
         ListTag marks = new ListTag();
         scar.marks.forEach(mark -> marks.add(mark.save()));
         tag.put("marks", marks);
         entity.entityData.set(GEOMETRY, tag);
         entity.source = scar;
         entity.toughness = 12.0 + cells.cardinality() / 64.0 * (1.0 + net.minecraft.util.Mth.clamp(material.getDestroySpeed(level, origin), 0.0F, 12.0F) * 0.22);
         entity.body.push(impulse, cells.cardinality());
         entity.setPos(entity.body.position.x, entity.body.position.y, entity.body.position.z);
         level.addFreshEntity(entity);
      }
   }

   @Override
   protected void defineSynchedData() {
      entityData.define(GEOMETRY, new CompoundTag());
      entityData.define(ROTATION, new Quaternionf());
      entityData.define(UNTIL, 0L);
   }

   @Override
   public net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ClientGamePacketListener> getAddEntityPacket() {
      return net.minecraftforge.network.NetworkHooks.getEntitySpawningPacket(this);
   }

   @Override
   public void onProjectileHit(Entity projectile, net.minecraft.world.phys.EntityHitResult hit, DamageSource source, float damage) {
      hurt(source, damage);
   }

   public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
      super.onSyncedDataUpdated(key);
      if (key == GEOMETRY) {
         CompoundTag tag = (CompoundTag)this.entityData.get(GEOMETRY);
         this.cells = BitSet.valueOf(tag.getLongArray("cells"));
         if (this.cells.isEmpty()) {
            return;
         }

         this.origin = BlockPos.of(tag.getLong("origin"));
         this.material = Block.stateById(tag.getInt("block"));
         this.marks = tag.getList("marks", 10).stream().map(t -> Scuff.load((CompoundTag)t)).toList();
         this.body = new FragmentBody(this.origin, this.cells);
         double x0 = 1.0;
         double y0 = 1.0;
         double z0 = 1.0;
         double x1 = 0.0;
         double y1 = 0.0;
         double z1 = 0.0;

         for (int i = this.cells.nextSetBit(0); i >= 0; i = this.cells.nextSetBit(i + 1)) {
            int x = i & 15;
            int y = i >> 4 & 15;
            int z = i >> 8;
            x0 = Math.min(x0, x / 16.0);
            y0 = Math.min(y0, y / 16.0);
            z0 = Math.min(z0, z / 16.0);
            x1 = Math.max(x1, (x + 1) / 16.0);
            y1 = Math.max(y1, (y + 1) / 16.0);
            z1 = Math.max(z1, (z + 1) / 16.0);
         }

         this.localBounds = new AABB(x0, y0, z0, x1, y1, z1);
      }

      if (this.localBounds != null && (key == GEOMETRY || key == ROTATION)) {
         this.setBoundingBox(this.makeBoundingBox());
      }
   }

   protected AABB makeBoundingBox() {
      if (this.localBounds == null) {
         return super.makeBoundingBox();
      } else {
         AABB b = this.localBounds;
         Quaterniond rot = new Quaterniond((Quaternionfc)this.entityData.get(ROTATION));
         Matrix3d ext = new Matrix3d().rotation(rot);
         double dx = b.getXsize() / 2.0;
         double dy = b.getYsize() / 2.0;
         double dz = b.getZsize() / 2.0;
         double rx = Math.abs(ext.m00) * dx + Math.abs(ext.m10) * dy + Math.abs(ext.m20) * dz;
         double ry = Math.abs(ext.m01) * dx + Math.abs(ext.m11) * dy + Math.abs(ext.m21) * dz;
         double rz = Math.abs(ext.m02) * dx + Math.abs(ext.m12) * dy + Math.abs(ext.m22) * dz;
         Vec3 mid = b.getCenter();
         Vector3d c = new Vector3d(mid.x, mid.y, mid.z).sub(this.body.center).rotate(rot).add(this.getX(), this.getY(), this.getZ());
         return new AABB(c.x - rx, c.y - ry, c.z - rz, c.x + rx, c.y + ry, c.z + rz);
      }
   }

   public boolean isPickable() {
      return !this.isRemoved() && this.body != null;
   }

   public BlockPos origin() {
      return this.origin;
   }

   public BitSet cells() {
      return this.cells;
   }

   public BlockState material() {
      return this.material;
   }

   public List<Scuff> marks() {
      return this.marks;
   }

   public FragmentBody body() {
      return this.body;
   }

   public Quaternionf orientation() {
      return (Quaternionf)this.entityData.get(ROTATION);
   }

   public long deadline() {
      return (Long)this.entityData.get(UNTIL);
   }

   public Vec3 clip(Vec3 from, Vec3 to) {
      if (this.body == null) {
         return null;
      } else {
         Vec3 delta = to.subtract(from);
         double length = delta.length();
         if (length < 1.0E-8) {
            return null;
         } else {
            Quaterniond inv = new Quaterniond(this.orientation()).conjugate();
            Vector3d a = new Vector3d(from.x - this.getX(), from.y - this.getY(), from.z - this.getZ()).rotate(inv).add(this.body.center);
            Vector3d d = new Vector3d(delta.x, delta.y, delta.z).div(length).rotate(inv);
            Vec3 start = new Vec3(a.x, a.y, a.z);
            Vec3 dir = new Vec3(d.x, d.y, d.z);
            AABB box = new AABB(0.0, 0.0, 0.0, 1.0, 1.0, 1.0);
            Vec3 entry = box.contains(start) ? start : (Vec3)box.clip(start, start.add(dir.scale(length))).orElse(null);
            if (entry == null) {
               return null;
            } else {
               double offset = start.distanceTo(entry);
               Grid.Path path = Grid.trace(this.cells, EMPTY, entry, dir, length - offset);
               return Double.isFinite(path.first()) ? from.add(delta.scale((offset + path.first()) / length)) : null;
            }
         }
      }
   }

   public void tick() {
      super.tick();
      if (this.level() instanceof ServerLevel level) {
         LevelChunk var5 = level.getChunkSource().getChunkNow(this.origin.getX() >> 4, this.origin.getZ() >> 4);
         if (this.body != null
            && var5 != null
            && !Scars.get(var5).entries.isEmpty()
            && Scars.get(var5).entries.get(this.origin.asLong()) == this.source
            && this.source.recoverAt > level.getGameTime()
            && !(this.getY() < level.getMinBuildHeight() - 8)) {
            this.entityData.set(UNTIL, this.source.recoverAt);
            Long2ObjectOpenHashMap<BitSet> shapes = new Long2ObjectOpenHashMap();
            MutableBlockPos cursor = new MutableBlockPos();
            this.body.step((x, y, z) -> {
               cursor.set(x, y, z);
               BitSet cells = (BitSet)shapes.get(cursor.asLong());
               if (cells == null) {
                  LevelChunk near = level.getChunkSource().getChunkNow(cursor.getX() >> 4, cursor.getZ() >> 4);
                  if (near == null) {
                     return true;
                  }

                  cells = Grid.solid(near.getBlockState(cursor).getCollisionShape(level, cursor));
                  if (!Scars.get(near).entries.isEmpty()) {
                     BlockScar scar = Scars.get(near).entries.get(cursor.asLong());
                     if (scar != null) {
                        cells.andNot(scar.holes);
                     }
                  }

                  shapes.put(cursor.asLong(), cells);
               }

               return cells.get(Grid.index(Mth.floor(x * 16.0) & 15, Mth.floor(y * 16.0) & 15, Mth.floor(z * 16.0) & 15));
            }, level.getGameTime());
            this.entityData.set(ROTATION, new Quaternionf(this.body.rotation));
            this.setPos(this.body.position.x, this.body.position.y, this.body.position.z);
         } else {
            this.discard();
         }
      }
   }

   public boolean hurt(DamageSource hit, float amount) {
      if (this.level() instanceof ServerLevel level && !this.isRemoved() && this.source != null && amount > 0.0F) {
         LevelChunk chunk = level.getChunkSource().getChunkNow(this.origin.getX() >> 4, this.origin.getZ() >> 4);
         if (chunk != null
            && !Scars.get(chunk).entries.isEmpty()
            && Scars.get(chunk).entries.get(this.origin.asLong()) == this.source
            && this.source.recoverAt > level.getGameTime()) {
            Entity direct = hit.getDirectEntity();
            if (direct == null) {
               return false;
            } else if (!(hit.getEntity() instanceof Player p && (!p.mayBuild() || !level.mayInteract(p, this.origin)))) {
               Vec3 direction = direct instanceof Projectile ? direct.getDeltaMovement().normalize() : direct.getLookAngle();
               this.body.push(direction.scale(net.minecraft.util.Mth.clamp(0.12 + 0.008 * amount, 0.12, 0.7)), this.cells.cardinality());
               this.damage += amount;
               Recovery.track(chunk, this.source);
               chunk.setUnsaved(true);
               ScarUpdates.changed(level, this.origin.asLong());
               boolean broken = this.damage >= this.toughness;
               BlockParticleOption chip = new BlockParticleOption(ModHoles.CHIP.get(), this.material);

               for (int i = 0; i < (broken ? 20 : 3); i++) {
                  Vec3 v = direction.scale(0.08 + this.random.nextDouble() * 0.12)
                     .add((this.random.nextDouble() - 0.5) * 0.16, this.random.nextDouble() * 0.12, (this.random.nextDouble() - 0.5) * 0.16);
                  level.sendParticles(chip, this.getX(), this.getY(), this.getZ(), 0, v.x, v.y, v.z, 1.0);
               }

               if (broken) {
                  this.discard();
               }

               return true;
            } else {
               return false;
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   protected void readAdditionalSaveData(CompoundTag tag) {
   }

   protected void addAdditionalSaveData(CompoundTag tag) {
   }
}
