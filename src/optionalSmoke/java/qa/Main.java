package qa;
import net.neoforged.fml.common.*;
import net.neoforged.bus.api.*;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
@Mod("holes_probe") @EventBusSubscriber(modid="holes_probe")
public class Main {
    @SubscribeEvent static void run(ServerStartedEvent event) throws Exception {
        var w=event.getServer().overworld();
        var p=new BlockPos(0,230,0);
        w.setBlockAndUpdate(p,Blocks.STONE.defaultBlockState());
        if (!w.destroyBlock(p,false)) throw new AssertionError("normal break");
        var chunk=w.getChunkAt(p);
        if (chunk.hasData(dev.perforation.ModHoles.SCARS) && chunk.getData(dev.perforation.ModHoles.SCARS).serializeNBT(w.registryAccess()).contains(Long.toString(p.asLong()))) throw new AssertionError("scar on mined block");
        if (net.neoforged.fml.ModList.get().isLoaded("tacz")) GunTest.setup(w);
        System.out.println("OPTIONAL_SERVER_OK");
    }
}
