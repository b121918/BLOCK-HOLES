package dev.perforation;

import com.mojang.serialization.Codec;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import net.minecraftforge.event.level.ChunkWatchEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod(ModHoles.ID)
public final class ModHoles {
    public static final String ID = "visceral_block_holes";
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, ID);
    private static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, ID);

    public static final RegistryObject<EntityType<FragmentEntity>> FRAGMENT = ENTITIES.register("fragment",
        () -> EntityType.Builder.<FragmentEntity>of(FragmentEntity::new, MobCategory.MISC)
            .sized(1, 1).clientTrackingRange(8).updateInterval(1).noSave().noSummon()
            .build(new ResourceLocation(ID, "fragment").toString()));
    public static final RegistryObject<ParticleType<BlockParticleOption>> CHIP = PARTICLES.register("block_chip",
        () -> new ParticleType<>(false, BlockParticleOption.DESERIALIZER) {
            @Override
            public Codec<BlockParticleOption> codec() {
                return BlockParticleOption.codec(this);
            }
        });

    public ModHoles() {
        var bus = FMLJavaModLoadingContext.get().getModEventBus();
        ENTITIES.register(bus);
        PARTICLES.register(bus);
        bus.addListener((RegisterCapabilitiesEvent event) -> event.register(Scars.class));
        MinecraftForge.EVENT_BUS.addGenericListener(LevelChunk.class, Scars::attach);
        MinecraftForge.EVENT_BUS.addListener(ModHoles::watch);
        HolesNetwork.register();
    }

    private static void watch(ChunkWatchEvent.Watch event) {
        Scars.get(event.getChunk()).entries.forEach((pos, scar) -> {
            if (scar.recoverAt == 0 || scar.recoverAt > event.getLevel().getGameTime()) {
                HolesNetwork.sendToPlayer(event.getPlayer(), ScarPacket.at(event.getLevel(), pos, scar, false));
            }
        });
    }
}
