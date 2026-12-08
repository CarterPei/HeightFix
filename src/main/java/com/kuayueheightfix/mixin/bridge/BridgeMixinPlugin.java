package com.kuayueheightfix.mixin.bridge;

import org.objectweb.asm.tree.ClassNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Map;

import static java.util.Map.entry;
import java.util.Set;

/**
 * 桥接层 Mixin 门控：目标类全部是 Hexie 自己的类，缺一个就整段跳过并留日志。
 *
 * <p>本层只注入 Hexie 的类，不改它的源文件，也不替换它的 jar；Hexie 升级后若方法签名变化，
 * 这里会因「目标不存在」直接跳过，退回原生行为（Hexie 车辆仍上不了 Kuayue 轨道），不会崩游戏。</p>
 */
public final class BridgeMixinPlugin implements IMixinConfigPlugin {

    private static final Logger LOGGER = LoggerFactory.getLogger("HeightFix");

    private static final Map<String, String> TARGETS = Map.ofEntries(
            entry("com.kuayueheightfix.mixin.bridge.CreateRailwayBackendSupportsMixin", "willow/train/hexie/compat/create/track/CreateRailwayBackend.class"),
            entry("com.kuayueheightfix.mixin.bridge.CreateRailwayBackendSurfaceHeightMixin", "willow/train/hexie/compat/create/track/CreateRailwayBackend.class"),
            entry("com.kuayueheightfix.mixin.bridge.BogeyRailwayRegistryAllowsMixin", "willow/train/hexie/core/api/railway/BogeyRailwayRegistry.class"),
            entry("com.kuayueheightfix.mixin.bridge.HexieAutoRouteDiagMixin", "willow/train/hexie/compat/create/signal/CreateAutomaticRouteData.class"),
            entry("com.kuayueheightfix.mixin.bridge.HexiePreviewDiagMixin", "willow/train/hexie/compat/create/signal/CreateWaypointSupport.class"),
            entry("com.kuayueheightfix.mixin.bridge.TrackRouteContinuityMixin", "willow/train/hexie/railway/graph/TrackRoute.class"),
            entry("com.kuayueheightfix.mixin.bridge.RigidCouplerClosureMixin", "willow/train/hexie/vehicle/kinematics/RigidCarriageSolver.class"),
            entry("com.kuayueheightfix.mixin.bridge.HexieMotionDiagMixin", "willow/train/hexie/compat/create/motion/CompatibilityTrain.class"),
            entry("com.kuayueheightfix.mixin.bridge.HexieCommandDiagMixin", "willow/train/hexie/vehicle/runtime/VehicleRuntime.class"),
            entry("com.kuayueheightfix.mixin.bridge.HexieTractionDiagMixin", "willow/train/hexie/vehicle/runtime/BogeyDefinition.class"),
            entry("com.kuayueheightfix.mixin.bridge.HexiePreviewExitDiagMixin",
                    "willow/train/hexie/compat/create/signal/CreateWaypointSupport.class"),
            entry("com.kuayueheightfix.mixin.bridge.HexieFindNextDiagMixin",
                    "willow/train/hexie/compat/create/signal/CreateWaypointSupport.class"));

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        String targetResource = TARGETS.get(mixinClassName);
        if (targetResource == null) {
            return true;
        }
        if (isPresent(targetResource)) {
            LOGGER.info("[HeightFix/Bridge] Mixin 判定：目标 {} 存在，应用 {}", targetClassName, mixinClassName);
            return true;
        }
        LOGGER.warn("[HeightFix/Bridge] Mixin 判定：目标 {} 不存在，跳过 {}（桥接不生效，退回原生行为）",
                targetClassName, mixinClassName);
        return false;
    }

    private static boolean isPresent(String resource) {
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        if (loader == null) {
            loader = BridgeMixinPlugin.class.getClassLoader();
        }
        return loader != null && loader.getResource(resource) != null;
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
        LOGGER.info("[HeightFix/Bridge] Mixin 已应用到 {}", targetClassName);
    }
}
