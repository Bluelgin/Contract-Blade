package com.maidweapon.port.mixin.tacz;

import java.util.List;
import java.util.Set;
import net.neoforged.fml.loading.LoadingModList;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

public final class TaczMixinGate implements IMixinConfigPlugin {
    @Override public boolean shouldApplyMixin(String target, String mixin) {
        var mods = LoadingModList.get();
        return mods != null && mods.getMods().stream().anyMatch(mod ->
                "tacz".equals(mod.getModId()) && com.maidweapon.port.compat.NativeTaczProjection.AUDITED_VERSION.equals(mod.getVersion().toString()));
    }
    @Override public void onLoad(String mixinPackage) {}
    @Override public String getRefMapperConfig() { return null; }
    @Override public void acceptTargets(Set<String> own, Set<String> other) {}
    @Override public List<String> getMixins() { return null; }
    @Override public void preApply(String target, ClassNode node, String name, IMixinInfo mixin) {}
    @Override public void postApply(String target, ClassNode node, String name, IMixinInfo mixin) {}
}
