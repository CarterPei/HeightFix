package com.kuayueheightfix.mixin;

import org.objectweb.asm.tree.ClassNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 反向模块的 Mixin 门控：只在目标类确实存在于 classpath 时应用，缺失则跳过并留下日志。
 *
 * <p>目标全部是 Create 自身的类，因此不依赖 Hexie / Kuayue 的类结构；对方改版不会导致
 * {@code NoClassDefFoundError}。</p>
 */
public final class KuayueFixMixinPlugin implements IMixinConfigPlugin {

    private static final Logger LOGGER = LoggerFactory.getLogger("HeightFix");

    private static final Map<String, String> TARGETS = Map.of(
            "com.kuayueheightfix.mixin.CarriageBogeyAccessor",
            "com/simibubi/create/content/trains/entity/CarriageBogey.class",
            "com.kuayueheightfix.mixin.CarriageIncompatibleMixin",
            "com/simibubi/create/content/trains/entity/Carriage.class",
            "com.kuayueheightfix.mixin.NavigationPathfindingMixin",
            "com/simibubi/create/content/trains/entity/Navigation.class",
            "com.kuayueheightfix.mixin.NavigationRouteDiagMixin",
            "com/simibubi/create/content/trains/entity/Navigation.class",
            "com.kuayueheightfix.mixin.ScheduleRuntimeDiagMixin",
            "com/simibubi/create/content/trains/schedule/ScheduleRuntime.class",
            "com.kuayueheightfix.mixin.TrainEntityLiftMixin",
            "com/simibubi/create/content/trains/entity/Carriage$DimensionalCarriageEntity.class");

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
            LOGGER.info("[HeightFix/Reverse] Mixin 判定：目标 {} 存在，应用 {}", targetClassName, mixinClassName);
            return true;
        }
        LOGGER.warn("[HeightFix/Reverse] Mixin 判定：目标 {} 不存在，跳过 {}（该方向不会生效）",
                targetClassName, mixinClassName);
        return false;
    }

    private static boolean isPresent(String resource) {
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        if (loader == null) {
            loader = KuayueFixMixinPlugin.class.getClassLoader();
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
        LOGGER.info("[HeightFix/Reverse] Mixin 已应用到 {}", targetClassName);
    }
}
