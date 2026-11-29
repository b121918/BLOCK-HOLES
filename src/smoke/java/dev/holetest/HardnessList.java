package dev.holetest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
@EventBusSubscriber(modid="holes_probe")
public class HardnessList {
    @SubscribeEvent static void export(ServerTickEvent.Post e) {
        if (!Boolean.getBoolean("holes.hardness")) return;
        var w = e.getServer().overworld();
        var pos = new BlockPos(4, 205, 4);
        for (var block : BuiltInRegistries.BLOCK) {
            var id = BuiltInRegistries.BLOCK.getKey(block);
            if (!id.getNamespace().equals("minecraft")) continue;
            var state = block.defaultBlockState();
            System.out.println("BLOCKVALUE " + state.getDestroySpeed(w,pos) + " " + id.getPath() + " " + state.hasBlockEntity() + " " + state.isCollisionShapeFullBlock(w,pos));
        }
        e.getServer().halt(false);
    }
}
