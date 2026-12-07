package com.hexieheightfix.mixin;

import net.neoforged.fml.loading.LoadingModList;
import net.neoforged.neoforgespi.language.IModInfo;
import org.objectweb.asm.tree.ClassNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

public final class HeightFixMixinPlugin implements IMixinConfigPlugin {

    private static final Logger LOGGER = LoggerFactory.getLogger("HeightFix");

    private static final Set<String> OUR_MIXINS = Set.of(
            "com.hexieheightfix.mixin.TrackHeightMixin",
            "com.hexieheightfix.mixin.BogeyCompatibilityMixin",
            "com.hexieheightfix.mixin.CarriageBogeyAccessor",
            "com.hexieheightfix.mixin.CarriageIncompatibleMixin",
            "com.hexieheightfix.mixin.NavigationPathfindingMixin",
            "com.hexieheightfix.mixin.TrainEntityLiftMixin");

    private static final String HEXIE_TARGET_RESOURCE =
            "willow/train/hexie/compat/create/track/CreateRailwayBackend.class";

    private static final String HEXIE_MOD_ID = "hexie";

    private static Boolean hexiePresent;

    @Override
    public void onLoad(String mixinPackage) {

    }

    @Override
    public String getRefMapperConfig() {

        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (!OUR_MIXINS.contains(mixinClassName)) {
            return true;
        }
        boolean present = isHexiePresent();
        if (present) {
            LOGGER.info("[HeightFix] Mixin 判定：目标 {}，Hexie 已安装，应用 Mixin", targetClassName);
        } else {
            LOGGER.warn("[HeightFix] Mixin 判定：目标 {}，Hexie 未安装，跳过 Mixin（高度补偿不会生效）",
                    targetClassName);
        }
        return present;
    }

    private static boolean isHexiePresent() {
        if (hexiePresent != null) {
            return hexiePresent;
        }

        ClassLoader cl = Thread.currentThread().getContextClassLoader();
        if (cl == null) {
            cl = HeightFixMixinPlugin.class.getClassLoader();
        }
        if (cl != null) {
            try {
                if (cl.getResource(HEXIE_TARGET_RESOURCE) != null) {
                    hexiePresent = Boolean.TRUE;
                    return true;
                }
            } catch (Throwable ignored) {

            }
        }

        LoadingModList list = null;
        try {
            list = LoadingModList.get();
        } catch (Throwable ignored) {

        }

        if (list == null) {

            return true;
        }

        try {
            if (list.findResource(HEXIE_TARGET_RESOURCE) != null) {
                hexiePresent = Boolean.TRUE;
                return true;
            }
        } catch (Throwable ignored) {

        }

        try {
            if (list.getModFileById(HEXIE_MOD_ID) != null) {
                hexiePresent = Boolean.TRUE;
                return true;
            }
        } catch (Throwable ignored) {

        }

        try {
            for (IModInfo info : list.getMods()) {
                if (HEXIE_MOD_ID.equals(info.getModId())) {
                    hexiePresent = Boolean.TRUE;
                    return true;
                }
            }

            hexiePresent = Boolean.FALSE;
            return false;
        } catch (Throwable ignored) {

            LOGGER.warn("[HeightFix] 无法可靠判断 Hexie 是否安装，保守应用 Mixin"
                    + "（若 Hexie 缺失，仅记录告警，不会崩溃）");
            return true;
        }
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {

    }

    @Override
    public List<String> getMixins() {

        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {

    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {

        LOGGER.info("[HeightFix] Mixin 已成功应用到 {}", targetClassName);
    }
}
