package dev.perforation;

import java.util.List;
import java.util.Set;
import net.neoforged.fml.loading.LoadingModList;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

public final class HolesMixinPlugin implements IMixinConfigPlugin {
    public boolean shouldApplyMixin(String target, String mixin) {
        var mods = LoadingModList.get();
        boolean guns = mods.getModFileById("tacz") != null;
        boolean tweaks = mods.getModFileById("tacztweaks") != null;
        return switch (mixin.substring(mixin.lastIndexOf('.') + 1)) {
            case "BulletAccess", "BulletHoleLayerMixin" -> guns;
            case "ImpactMixin" -> guns && tweaks;
            case "NativeBulletMixin" -> guns && !tweaks;
            case "ArmyAimMixin", "ArmySoldierSightMixin", "ArmySuppressionMixin", "ArmyVisibilityMixin" ->
                mods.getModFileById("steves_army") != null;
            default -> true;
        };
    }

    public void onLoad(String pkg) {}
    public String getRefMapperConfig() { return null; }
    public void acceptTargets(Set<String> mine, Set<String> others) {}
    public List<String> getMixins() { return null; }
    public void preApply(String target, ClassNode node, String name, IMixinInfo info) {}
    public void postApply(String target, ClassNode node, String name, IMixinInfo info) {}
}
