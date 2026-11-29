package dev.perforation;

import net.neoforged.fml.common.Mod;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkWatchEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import java.util.function.Supplier;
import net.minecraft.core.particles.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import com.mojang.serialization.MapCodec;

@Mod(ModHoles.ID)
public final class ModHoles {
    public static final String ID = "visceral_block_holes";
    private static final DeferredRegister<AttachmentType<?>> TYPES = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, ID);
    public static final Supplier<AttachmentType<Scars>> SCARS = TYPES.register("scars", () -> AttachmentType.serializable(Scars::new).build());
    private static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(Registries.PARTICLE_TYPE, ID);
    public static final Supplier<ParticleType<BlockParticleOption>> CHIP = PARTICLES.register("block_chip", () -> new ParticleType<BlockParticleOption>(false) {
        public MapCodec<BlockParticleOption> codec() { return BlockParticleOption.codec(this); }
        public StreamCodec<? super RegistryFriendlyByteBuf, BlockParticleOption> streamCodec() { return BlockParticleOption.streamCodec(this); }
    });

    public ModHoles(IEventBus events) {
        TYPES.register(events);
        PARTICLES.register(events);
        events.addListener(ModHoles::network);
        NeoForge.EVENT_BUS.addListener(ModHoles::watch);
    }

    private static void network(RegisterPayloadHandlersEvent e) {
        e.registrar("2").playToClient(ScarPacket.TYPE, ScarPacket.CODEC, (p, ctx) -> dev.perforation.client.ClientScars.receive(p));
    }
    private static void watch(ChunkWatchEvent.Sent e) {
        var chunk = e.getChunk();
        if (chunk.hasData(SCARS)) {
            chunk.getData(SCARS).entries.forEach((pos, scar) -> {
                if (scar.removedState == null && (scar.recoverAt == 0 || scar.recoverAt > chunk.getLevel().getGameTime()))
                    PacketDistributor.sendToPlayer(e.getPlayer(), ScarPacket.at(pos, scar));
            });
        }
    }
}
