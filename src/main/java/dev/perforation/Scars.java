package dev.perforation;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.AttachCapabilitiesEvent;

public final class Scars implements ICapabilitySerializable<CompoundTag> {
    private static final Capability<Scars> TYPE = CapabilityManager.get(new CapabilityToken<>() {});
    private final LazyOptional<Scars> value = LazyOptional.of(() -> this);
    final Map<Long, BlockScar> entries = new HashMap<>();

    static void attach(AttachCapabilitiesEvent<LevelChunk> event) {
        if (event.getObject().getLevel() instanceof ServerLevel) {
            var scars = new Scars();
            event.addCapability(new ResourceLocation(ModHoles.ID, "scars"), scars);
            event.addListener(scars.value::invalidate);
        }
    }

    static Scars get(LevelChunk chunk) {
        return chunk.getCapability(TYPE).orElseThrow(() -> new IllegalStateException("Missing block scar capability"));
    }

    public static void clear(LevelChunk chunk, BlockPos pos) {
        if (chunk.getLevel() instanceof ServerLevel level && get(chunk).entries.remove(pos.asLong()) != null) {
            chunk.setUnsaved(true);
            ScarUpdates.changed(level, pos.asLong());
        }
    }

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> capability, Direction side) {
        return TYPE.orEmpty(capability, value);
    }

    @Override
    public CompoundTag serializeNBT() {
        var tag = new CompoundTag();
        entries.forEach((pos, scar) -> tag.put(Long.toString(pos), scar.save()));
        return tag;
    }

    @Override
    public void deserializeNBT(CompoundTag tag) {
        entries.clear();
        for (String key : tag.getAllKeys()) {
            entries.put(Long.parseLong(key), BlockScar.load(tag, key));
        }
    }
}
