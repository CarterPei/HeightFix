package com.kuayueheightfix;

import com.kuayueheightfix.compat.KuayueTrackTypes;
import com.kuayueheightfix.config.KuayueHeightConfig;
import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import org.slf4j.Logger;

/**
 * 反向模块入口（Hexie 列车 → Kuayue 轨道）。由主入口 {@code HexieHeightFix} 调用，
 * 本身不是独立模组。
 */
public final class KuayueHeightFix {

    private static final Logger LOGGER = LogUtils.getLogger();

    private KuayueHeightFix() {
    }

    public static void init(IEventBus modEventBus, ModContainer modContainer) {
        KuayueHeightConfig.register(modContainer);

        modEventBus.addListener(ModConfigEvent.Loading.class, event -> invalidate("加载"));
        modEventBus.addListener(ModConfigEvent.Reloading.class, event -> invalidate("重载"));
        modEventBus.addListener(FMLCommonSetupEvent.class, event -> event.enqueueWork(KuayueHeightFix::selfCheck));

        boolean hexie = ModList.get().isLoaded("hexie");
        boolean kuayue = ModList.get().isLoaded("kuayue");
        LOGGER.info("[HeightFix/Reverse] 反向模块已注册。hexie={}，kuayue={}", hexie ? "已安装" : "未安装",
                kuayue ? "已安装" : "未安装");
        if (!kuayue) {
            LOGGER.info("[HeightFix/Reverse] 未检测到 Kuayue，反向 Mixin 不会加载，本方向不做任何改动。");
        }
        if (!hexie) {
            LOGGER.info("[HeightFix/Reverse] 未检测到 Hexie：无 Hexie 转向架时本方向不会修改任何车厢高度。");
        }
    }

    private static void invalidate(String reason) {
        KuayueHeightConfig.bumpRevision();
        KuayueTrackTypes.invalidate();
        LOGGER.info("[HeightFix/Reverse] 配置{}，轨道类型缓存已失效", reason);
    }

    private static void selfCheck() {
        KuayueTrackTypes.invalidate();
        KuayueTrackTypes.allowed();
        try {
            LOGGER.info("[HeightFix/Reverse] 参数：enableEntityLift={}，entityLiftMeters={}，extraLiftPixels={}，"
                            + "onlyHexieBogey={}，relaxIncompatible={}，extendPathfinding={}，trackNamespace={}",
                    KuayueHeightConfig.entityLiftEnabled(),
                    String.format("%.4f", KuayueHeightConfig.entityLiftMeters()),
                    KuayueHeightConfig.extraLiftPixels(),
                    KuayueHeightConfig.onlyHexieBogey(),
                    KuayueHeightConfig.relaxIncompatible(),
                    KuayueHeightConfig.extendPathfinding(),
                    KuayueHeightConfig.trackNamespace());
            double expected = KuayueHeightConfig.kuayueRailHeight() - KuayueHeightConfig.hexieRailHeight();
            double configured = KuayueHeightConfig.entityLiftMeters();
            if (Math.abs(configured - expected) > 0.02D) {
                LOGGER.warn("[HeightFix/Reverse] entityLiftMeters={} 与推导值 {} 不一致（差 {}），"
                                + "建议把 entityLiftMeters 设为 {}，或同步修改 hexieRailHeight / kuayueRailHeight",
                        String.format("%.4f", configured), String.format("%.4f", expected),
                        String.format("%.4f", Math.abs(configured - expected)), String.format("%.4f", expected));
            }
        } catch (IllegalStateException notReady) {
            LOGGER.info("[HeightFix/Reverse] 配置尚未就绪，参数将在就绪后生效");
        }
        try {
            LOGGER.info("[HeightFix/Reverse] 桥接：enabled={}，allowBogeyTravel={}，suppressEntityLift={}，"
                            + "轨面高度={} m",
                    KuayueHeightConfig.bridgeEnabled(),
                    KuayueHeightConfig.bridgeAllowsBogeyTravel(),
                    KuayueHeightConfig.bridgeSuppressesLift(),
                    String.format("%.4f", KuayueHeightConfig.kuayueRailHeight()));
        } catch (IllegalStateException notReady) {
            LOGGER.info("[HeightFix/Reverse] 桥接配置尚未就绪，稍后自动生效");
        }
    }
}
