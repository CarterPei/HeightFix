package com.hexieheightfix;

import com.hexieheightfix.compat.HeightSelfTest;
import com.hexieheightfix.config.TrackHeightConfig;
import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import org.slf4j.Logger;

@Mod(HexieHeightFix.MOD_ID)
public final class HexieHeightFix {

    public static final String MOD_ID = "heightfix";

    private static final Logger LOGGER = LogUtils.getLogger();

    public HexieHeightFix(IEventBus modEventBus, ModContainer modContainer) {
        TrackHeightConfig.register(modContainer);

        boolean hexie = ModList.get().isLoaded("hexie");
        LOGGER.info("[HeightFix] 已加载，hexie={}，create 要求 >= 6.0.10。", hexie ? "已安装" : "未安装");
        if (!hexie) {
            LOGGER.info("[HeightFix] 未检测到 Hexie，全部 Mixin 将被跳过，本模组不产生任何改动。");
        }

        try {
            LOGGER.info("[HeightFix] 参数：enableCompensation={}，offset={} m（hexieRailHeight={}，kuayueRailHeight={}）。",
                    TrackHeightConfig.enabled(),
                    String.format("%.4f", TrackHeightConfig.effectiveOffsetMeters()),
                    String.format("%.4f", TrackHeightConfig.hexieRailHeight()),
                    String.format("%.4f", TrackHeightConfig.kuayueRailHeight()));
        } catch (Throwable notReady) {
            LOGGER.info("[HeightFix] 配置尚未加载完成，参数将在就绪后生效。");
        }

        modEventBus.addListener(FMLCommonSetupEvent.class, event -> event.enqueueWork(HeightSelfTest::run));

        com.kuayueheightfix.KuayueHeightFix.init(modEventBus, modContainer);
    }
}
