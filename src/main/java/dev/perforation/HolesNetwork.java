package dev.perforation;

import dev.perforation.client.ClientScars;
import dev.perforation.client.Fragments;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class HolesNetwork {
    private static final String VERSION = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
        new ResourceLocation(ModHoles.ID, "main"), () -> VERSION, VERSION::equals, VERSION::equals);

    private HolesNetwork() {}

    static void register() {
        clientMessage(0, ScarPacket.class, ScarPacket::encode, ScarPacket::decode,
            packet -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientScars.receive(packet)));
        clientMessage(1, ChipFlight.class, ChipFlight::encode, ChipFlight::decode,
            packet -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> Fragments.launch(packet)));
        clientMessage(2, RicochetMotion.class, RicochetMotion::encode, RicochetMotion::decode,
            packet -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientScars.ricochet(packet)));
    }

    private static <T> void clientMessage(int id, Class<T> type, BiConsumer<T, FriendlyByteBuf> writer,
                                          Function<FriendlyByteBuf, T> reader, Consumer<T> handler) {
        CHANNEL.messageBuilder(type, id, NetworkDirection.PLAY_TO_CLIENT)
            .encoder(writer).decoder(reader).consumerMainThread((packet, context) -> handler.accept(packet)).add();
    }

    static void sendToPlayer(ServerPlayer player, ScarPacket packet) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    static void sendToChunk(LevelChunk chunk, Object packet) {
        CHANNEL.send(PacketDistributor.TRACKING_CHUNK.with(() -> chunk), packet);
    }

    public static void sendRicochet(Entity bullet, RicochetMotion packet) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> bullet), packet);
    }
}
