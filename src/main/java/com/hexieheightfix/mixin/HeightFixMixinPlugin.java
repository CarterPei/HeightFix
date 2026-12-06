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

/**
 * Mixin 配置插件。
 *
 * <p>本 Addon 的 Mixin 目标之一是 Hexie 的
 * {@code willow.train.hexie.compat.create.track.CreateRailwayBackend}（可选依赖），
 * 必须在 Hexie 未安装时跳过，否则「目标类缺失」会让 Mixin 配置加载失败。</p>
 *
 * <p><b>探测策略（v0.2.2）：</b>四路探测，<b>任何一路命中即视为已安装</b>；
 * 只有在「模组列表可读、且明确不含 hexie」时才跳过。</p>
 * <ol>
 *   <li>{@code ClassLoader.getResource}（不触发目标类加载）</li>
 *   <li>{@link LoadingModList#findResource(String)}（跨 mod 文件查资源）</li>
 *   <li>{@link LoadingModList#getModFileById(String)}</li>
 *   <li>{@link LoadingModList#getMods()} 遍历 {@code modId}</li>
 * </ol>
 * <p>若 {@code LoadingModList} 在极早期不可用（返回 null 或抛异常），则<b>保守选择「应用」</b>：
 * 目标类真的不存在时，mixin json 的 {@code defaultRequire: 0} 只会记录告警，
 * 不会让游戏崩溃。宁可多一条告警，也不要重演 v0.2.0/v0.2.1 的
 * 「探测误判 → 静默跳过 → 补偿完全无效且无任何日志」。</p>
 */
public final class HeightFixMixinPlugin implements IMixinConfigPlugin {

    private static final Logger LOGGER = LoggerFactory.getLogger("HeightFix");

    /** 本插件负责管控的 Mixin 类全名。 */
    private static final Set<String> OUR_MIXINS = Set.of(
            "com.hexieheightfix.mixin.TrackHeightMixin",
            "com.hexieheightfix.mixin.BogeyCompatibilityMixin",
            "com.hexieheightfix.mixin.CarriageBogeyAccessor",
            "com.hexieheightfix.mixin.CarriageIncompatibleMixin",
            "com.hexieheightfix.mixin.NavigationPathfindingMixin",
            "com.hexieheightfix.mixin.TrainEntityLiftMixin");

    /** Hexie 的目标类资源路径（资源探测不会触发目标类加载）。 */
    private static final String HEXIE_TARGET_RESOURCE =
            "willow/train/hexie/compat/create/track/CreateRailwayBackend.class";

    /** Hexie 的 modId。 */
    private static final String HEXIE_MOD_ID = "hexie";

    private static Boolean hexiePresent;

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
        boolean present = isHexiePresent();
        if (present) {
            LOGGER.info("[HeightFix] Mixin 判定：目标 {}，Hexie 已安装，应用 Mixin", targetClassName);
        } else {
            LOGGER.warn("[HeightFix] Mixin 判定：目标 {}，Hexie 未安装，跳过 Mixin（高度补偿不会生效）",
                    targetClassName);
        }
        return present;
    }

    /**
     * 判断 Hexie 是否存在：多路探测，命中即真；无法判断时保守返回 true。
     */
    private static boolean isHexiePresent() {
        if (hexiePresent != null) {
            return hexiePresent;
        }

        // 1) 类加载器资源探测（最轻量，不触发类初始化）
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
            // 无法判断：保守应用，由 defaultRequire:0 兜底，避免静默失效
            return true;
        }

        // 2) 在所有 mod 文件中直接查资源
        try {
            if (list.findResource(HEXIE_TARGET_RESOURCE) != null) {
                hexiePresent = Boolean.TRUE;
                return true;
            }
        } catch (Throwable ignored) {
            // 继续
        }

        // 3) 按 modId 查文件
        try {
            if (list.getModFileById(HEXIE_MOD_ID) != null) {
                hexiePresent = Boolean.TRUE;
                return true;
            }
        } catch (Throwable ignored) {
            // 继续
        }

        // 4) 遍历已扫描的 mod 列表
        try {
            for (IModInfo info : list.getMods()) {
                if (HEXIE_MOD_ID.equals(info.getModId())) {
                    hexiePresent = Boolean.TRUE;
                    return true;
                }
            }
            // 列表可读且明确不含 hexie -> 确实未安装
            hexiePresent = Boolean.FALSE;
            return false;
        } catch (Throwable ignored) {
            // 列表读取异常：不确定，保守应用
            LOGGER.warn("[HeightFix] 无法可靠判断 Hexie 是否安装，保守应用 Mixin"
                    + "（若 Hexie 缺失，仅记录告警，不会崩溃）");
            return true;
        }
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
        // 无需处理
    }

    @Override
    public List<String> getMixins() {
        // 不使用动态 Mixin，全部在 json 中静态声明
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        // 无需处理
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        // 实证：目标类已被成功改写。Mixin 只在目标类被加载时才应用，
        // 因此这条日志出现 = surfaceHeight 注入确定生效。
        LOGGER.info("[HeightFix] Mixin 已成功应用到 {}", targetClassName);
    }
}
