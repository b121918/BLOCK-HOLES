package dev.perforation;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

@EventBusSubscriber(modid=ModHoles.ID)
final class Recovery {
    private static final int DELAY = 30 * 20;
    private static final Map<ServerLevel, Set<LevelChunk>> active = new WeakHashMap<>();

    static boolean hasDamage(ServerLevel level) {
        var chunks = active.get(level);
        return chunks != null && !chunks.isEmpty();
    }

    static void track(LevelChunk chunk, BlockScar scar) {
        var level = (ServerLevel)chunk.getLevel();
        scar.recoverAt = level.getGameTime() + DELAY;
        active.computeIfAbsent(level, key -> new HashSet<>()).add(chunk);
    }

    @SubscribeEvent static void load(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getChunk() instanceof LevelChunk chunk)
                || !chunk.hasData(ModHoles.SCARS)) return;
        var entries = chunk.getData(ModHoles.SCARS).entries;
        if (entries.isEmpty()) return;
        active.computeIfAbsent(level, key -> new HashSet<>()).add(chunk);
        for (var scar : entries.values()) {
            if (scar.recoverAt == 0) {
                scar.recoverAt = level.getGameTime() + DELAY;
                chunk.setUnsaved(true);
            }
        }
    }

    @SubscribeEvent static void unload(ChunkEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var chunks = active.get(level);
        if (chunks != null) chunks.remove(event.getChunk());
    }

    @SubscribeEvent static void leave(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) active.remove(level);
    }

    @SubscribeEvent static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.getGameTime() % 5 != 0) return;
        var chunks = active.get(level);
        if (chunks == null || chunks.isEmpty()) return;
        for (var chunk : new ArrayList<>(chunks)) {
            var entries = chunk.getData(ModHoles.SCARS).entries;
            var expired = entries.entrySet().stream()
                    .filter(entry -> entry.getValue().recoverAt <= level.getGameTime())
                    .map(Map.Entry::getKey).toList();
            for (long key : expired) {
                var scar = entries.remove(key);
                if (scar == null) continue;
                var pos = BlockPos.of(key);
                if (scar.removedState != null) {
                    var original = NbtUtils.readBlockState(level.registryAccess().lookupOrThrow(Registries.BLOCK), scar.removedState);
                    if (level.getBlockState(pos) == original.getFluidState().createLegacyBlock())
                        level.setBlockAndUpdate(pos, original);
                } else {
                    ScarUpdates.changed(level,key);
                }
                chunk.setUnsaved(true);
            }
            if (entries.isEmpty()) chunks.remove(chunk);
        }
    }
}
