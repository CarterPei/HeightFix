package com.kuayueheightfix.mixin;

import net.neoforged.fml.loading.LoadingModList;
import net.neoforged.neoforgespi.language.IModInfo;
import org.objectweb.asm.tree.ClassNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/**
 * Mixin 配置插件 —— 在 Kuayue 未安装时跳过所有注入。
 *
 * <p>本模组的目标类是 Create 自己的类（{@code Carriage} / {@code Navigation} /
 * {@code Carriage$DimensionalCarriageEntity} / {@code CarriageBogey}），它们一定存在；
 * 但「放宽 Kuayue 轨道」「把 Kuayue 轨道并入寻路集合」在 Kuayue 缺失时毫无意义，
 * 且会无谓地改写 Create 的热路径。因此这里以 Kuayue 是否存在作为开关。</p>
 *
 * <p><b>探测策略</b>（与姊妹模组 HeightFix 同一套）：四路探测，命中即视为已安装；
 * {@code LoadingModList} 在极早期不可用时<b>保守应用</b>，由 mixin json 的
 * {@code defaultRequire: 0} 兜底 —— 宁可多一条告警，也不要重演「探测误判 → 静默跳过 →
 * 功能完全无效且无任何日志」。</p>
 */
public final class KuayueFixMixinPlugin implements IMixinConfigPlugin {

    private static final Logger LOGGER = LoggerFactory.getLogger("KuayueHeightFix");

    /** 本插件负责管控的 Mixin 类全名。 */
    private static final Set<String> OUR_MIXINS = Set.of(
            "com.kuayueheightfix.mixin.CarriageBogeyAccessor",
            "com.kuayueheightfix.mixin.CarriageIncompatibleMixin",
            "com.kuayueheightfix.mixin.NavigationPathfindingMixin",
            "com.kuayueheightfix.mixin.TrainEntityLiftMixin");

    /** Kuayue 的类资源路径（资源探测不会触发目标类加载）。 */
    private static final String KUAYUE_TARGET_RESOURCE =
            "willow/train/kuayue/initial/create/AllTrackMaterial.class";

    private static final String KUAYUE_MOD_ID = "kuayue";

    private static Boolean kuayuePresent;

    @Override
    public void onLoad(String mixinPackage) {
        // 无需初始化
    }

    @Override
    public String getRefMapperConfig() {
        // 生产环境（official mappings）不需要 refmap
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (!OUR_MIXINS.contains(mixinClassName)) {
            return true;
        }
        boolean present = isKuayuePresent();
        if (present) {
            LOGGER.info("[KuayueHeightFix] Mixin 判定：目标 {}，Kuayue 已安装，应用 Mixin", targetClassName);
        } else {
            LOGGER.warn("[KuayueHeightFix] Mixin 判定：目标 {}，Kuayue 未安装，跳过 Mixin（本模组不会生效）",
                    targetClassName);
        }
        return present;
    }

    private static boolean isKuayuePresent() {
        if (kuayuePresent != null) {
            return kuayuePresent;
        }

        // 1) 类加载器资源探测
        ClassLoader cl = Thread.currentThread().getContextClassLoader();
        if (cl == null) {
            cl = KuayueFixMixinPlugin.class.getClassLoader();
        }
        if (cl != null) {
            try {
                if (cl.getResource(KUAYUE_TARGET_RESOURCE) != null) {
                    kuayuePresent = Boolean.TRUE;
                    return true;
                }
            } catch (Throwable ignored) {
                // 继续尝试其他路径
            }
        }

        LoadingModList list = null;
        try {
            list = LoadingModList.get();
        } catch (Throwable ignored) {
            // 极早期不可用
        }
        if (list == null) {
            // 无法判断：保守应用
            return true;
        }

        try {
            if (list.findResource(KUAYUE_TARGET_RESOURCE) != null) {
                kuayuePresent = Boolean.TRUE;
                return true;
            }
        } catch (Throwable ignored) {
            // 继续
        }

        try {
            if (list.getModFileById(KUAYUE_MOD_ID) != null) {
                kuayuePresent = Boolean.TRUE;
                return true;
            }
        } catch (Throwable ignored) {
            // 继续
        }

        try {
            for (IModInfo info : list.getMods()) {
                if (KUAYUE_MOD_ID.equals(info.getModId())) {
                    kuayuePresent = Boolean.TRUE;
                    return true;
                }
            }
            kuayuePresent = Boolean.FALSE;
            return false;
        } catch (Throwable ignored) {
            LOGGER.warn("[KuayueHeightFix] 无法可靠判断 Kuayue 是否安装，保守应用 Mixin"
                    + "（若 Kuayue 缺失，仅记录告警，不会崩溃）");
            return true;
        }
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
        // 无需处理
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        // 无需处理
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        LOGGER.info("[KuayueHeightFix] Mixin 已成功应用到 {}", targetClassName);
    }
}
