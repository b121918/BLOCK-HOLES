package dev.perforation.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.perforation.ModHoles;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.TerrainParticle;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

@EventBusSubscriber(modid = "visceral_block_holes", value = Dist.CLIENT, bus = Bus.MOD)
public final class BlockChip extends TerrainParticle {
   private static final int[][] FACES = new int[][]{{0, 4, 6, 2}, {1, 3, 7, 5}, {0, 1, 5, 4}, {2, 6, 7, 3}, {0, 2, 3, 1}, {4, 5, 7, 6}};
   private final float size;
   private final float spin;
   private final Quaternionf orientation = new Quaternionf();
   private final Vector3f[] corners = new Vector3f[8];
   private float angle;
   private float previous;

   private BlockChip(BlockParticleOption material, ClientLevel world, double x, double y, double z, double dx, double dy, double dz) {
      super(world, x, y, z, dx, dy, dz, material.getState());
      this.xd = dx;
      this.yd = dy;
      this.zd = dz;
      this.size = 0.018F + this.random.nextFloat() * 0.022F;
      this.spin = (this.random.nextFloat() - 0.5F) * 0.8F;

      for (int i = 0; i < this.corners.length; i++) {
         this.corners[i] = new Vector3f();
      }

      this.lifetime = 22 + this.random.nextInt(12);
      this.setSize(this.size * 2.0F, this.size * 2.0F);
   }

   @SubscribeEvent
   static void register(RegisterParticleProvidersEvent event) {
      event.registerSpecial(ModHoles.CHIP.get(), BlockChip::new);
   }

   public void tick() {
      this.previous = this.angle;
      if (!this.onGround) {
         this.angle = this.angle + this.spin;
      }

      super.tick();
   }

   public void render(VertexConsumer vertices, Camera camera, float partial) {
      Vec3 eye = camera.getPosition();
      float cx = (float)(Mth.lerp(partial, this.xo, this.x) - eye.x);
      float cy = (float)(Mth.lerp(partial, this.yo, this.y) - eye.y);
      float cz = (float)(Mth.lerp(partial, this.zo, this.z) - eye.z);
      float rotation = Mth.lerp(partial, this.previous, this.angle);
      this.orientation.rotationXYZ(rotation, 0.65F * rotation, 0.35F * rotation);
      float scale = this.size * Math.min(1.0F, (this.lifetime - this.age + 1) / 5.0F);

      for (int i = 0; i < this.corners.length; i++) {
         this.corners[i]
            .set((i & 1) == 0 ? -scale : scale, (i & 2) == 0 ? -scale * 0.7F : scale * 0.7F, (i & 4) == 0 ? -scale : scale)
            .rotate(this.orientation);
      }

      int light = this.getLightColor(partial);

      for (int face = 0; face < 6; face++) {
         float shade = face < 2 ? 0.85F : (face == 2 ? 0.65F : (face == 3 ? 1.0F : 0.78F));

         for (int k = 0; k < 4; k++) {
            int corner = FACES[face][k];
            Vector3f p = this.corners[corner];
            vertices.vertex(cx + p.x, cy + p.y, cz + p.z)
               .uv(k < 2 ? this.getU0() : this.getU1(), k != 0 && k != 3 ? this.getV1() : this.getV0())
               .color(this.rCol * shade, this.gCol * shade, this.bCol * shade, this.alpha)
               .uv2(light).endVertex();
         }
      }
   }
}
