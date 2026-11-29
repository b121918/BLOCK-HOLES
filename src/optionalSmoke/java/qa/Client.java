package qa;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.minecraft.client.Minecraft;
@EventBusSubscriber(modid="holes_probe", value=Dist.CLIENT)
public class Client {
    static int frames;
    @SubscribeEvent static void tick(RenderFrameEvent.Post e) {
        var mc=Minecraft.getInstance();
        if(mc.player!=null && mc.level!=null && ++frames==35) {
            System.out.println("OPTIONAL_CLIENT_OK");
            mc.stop();
        }
    }
}