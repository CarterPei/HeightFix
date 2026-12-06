package com.kuayueheightfix;

import com.hexieheightfix.HexieHeightFix;
import com.kuayueheightfix.compat.KuayueTrackTypes;
import com.kuayueheightfix.config.KuayueHeightConfig;
import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import org.slf4j.Logger;

/**
 * KuayueHeightFix —— 让 Hexie（CRH 和谐号）的转向架与列车适配 Kuayue（跨越）轨道的功能模块。
 *
 * <p><b>v1.0.0-alpha 起的打包方式变更：</b>本类不再是独立模组。原先的
 * {@code @Mod("kuayueheightfix")} 已移除，与正方向（{@code com.hexieheightfix}）
 * 一起打包进同一个 jar，统一由 {@link HexieHeightFix} 以 modId {@code heightfix} 入口。</p>
 *
 * <p>方向对比：</p>
 * <ul>
 *   <li>正方向（com.hexieheightfix）：Kuayue / Create 列车 → 跑在 <b>Hexie</b> 轨道上
 *       （抬升 +0.4375，放宽判定，扩充 Hexie 寻路）；</li>
 *   <li>本模块（com.kuayueheightfix）：Hexie 列车 → 跑在 <b>Kuayue</b> 轨道上
 *       （压低 −0.375，放宽判定，扩充 Kuayue 寻路）。</li>
 * </ul>
 *
 * <p>两侧判定条件互斥（按轨道命名空间 + 转向架命名空间区分），全部注入都使用可链式
 * 叠加的 MixinExtras {@code @WrapOperation} 与可叠加的 {@code @Inject(RETURN)}，
 * 因此同处一个 jar、共用一套加载器也不会互相覆盖。</p>
 *
 * <p>职责边界：不修改 Create / Hexie / Kuayue 的任何代码、模型与存档数据。</p>
 */
public final class KuayueHeightFix {

    private static final Logger LOGGER = LogUtils.getLogger();

    private KuayueHeightFix() {
    }

    /**
     * 由 {@link HexieHeightFix} 的模组构造函数调用（同一次构造、同一个 ModContainer）。
     *
     * @param modEventBus 模组事件总线
     * @param modContainer 承载 {@code heightfix} 的容器（配置将登记到这个容器上）
     */
    public static void init(IEventBus modEventBus, ModContainer modContainer) {
        KuayueHeightConfig.register(modContainer);

        boolean hexie = ModList.get().isLoaded("hexie");
        boolean kuayue = ModList.get().isLoaded("kuayue");

        LOGGER.info("[HeightFix/Kuayue] 反向模块已加载。hexie={}，kuayue={}，Create 要求 >= 6.0.10。",
                hexie ? "已安装" : "未安装", kuayue ? "已安装" : "未安装");
        if (!kuayue) {
            LOGGER.info("[HeightFix/Kuayue] 未检测到 Kuayue，本方向的所有 Mixin 将被跳过，不做任何改动。");
        }
        if (!hexie) {
            LOGGER.info("[HeightFix/Kuayue] 未检测到 Hexie：本方向主要面向 Hexie 列车，"
                    + "无 Hexie 时除了放过 Create 列车驶上 Kuayue 轨道外没有别的作用。");
        }

        try {
            LOGGER.info("[HeightFix/Kuayue] 参数：enableEntityLift={}，entityLiftMeters={}，extraLiftPixels={}，"
                            + "onlyHexieBogey={}，trackNamespace={}",
                    KuayueHeightConfig.entityLiftEnabled(),
                    String.format("%.4f", KuayueHeightConfig.entityLiftMeters()),
                    KuayueHeightConfig.extraLiftPixels(),
                    KuayueHeightConfig.onlyHexieBogey(),
                    KuayueHeightConfig.trackNamespace());
        } catch (Throwable notReady) {
            LOGGER.info("[HeightFix/Kuayue] 配置尚未加载完成，参数将在配置就绪后生效。");
        }

        // 启动自检：把解析到的 Kuayue 轨道类型写进日志，使「寻路扩充是否可用」不依赖存档里是否有 Kuayue 轨道。
        modEventBus.addListener(FMLCommonSetupEvent.class, event -> event.enqueueWork(KuayueTrackTypes::all));
    }
}
