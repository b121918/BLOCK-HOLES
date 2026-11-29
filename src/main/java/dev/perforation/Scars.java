package dev.perforation;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.common.util.INBTSerializable;

public final class Scars implements INBTSerializable<CompoundTag> {
    final Map<Long, BlockScar> entries = new HashMap<>();

    public static void clear(LevelChunk chunk, BlockPos pos) {
        if (!(chunk.getLevel() instanceof ServerLevel level) || !chunk.hasData(ModHoles.SCARS)) return;
        if (chunk.getData(ModHoles.SCARS).entries.remove(pos.asLong()) != null) {
            chunk.setUnsaved(true);
            ScarUpdates.changed(level,pos.asLong());
        }
    }

    public CompoundTag serializeNBT(HolderLookup.Provider registries) {
        var tag = new CompoundTag();
        entries.forEach((pos, cells) -> tag.put(Long.toString(pos), cells.save()));
        return tag;
    }

    public void deserializeNBT(HolderLookup.Provider registries, CompoundTag tag) {
        entries.clear();
        for (String key : tag.getAllKeys()) {
            entries.put(Long.parseLong(key), BlockScar.load(tag,key));
        }
    }
}
