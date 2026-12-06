package com.hexieheightfix;

import com.hexieheightfix.compat.HeightSelfTest;
import com.hexieheightfix.config.TrackHeightConfig;
import com.kuayueheightfix.KuayueHeightFix;
import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import org.slf4j.Logger;

/**
 * HeightFix —— 解决 Hexie 与 Kuayue 铁路模组轨道高度差异的 Create 兼容 Addon。
 *
 * <p><b>单一入口：</b>整个 jar 只有一个 modId（{@code heightfix}），同时承载两个方向：</p>
 * <ul>
 *   <li>正方向（本包）：Kuayue / Create 列车 → 跑在 <b>Hexie</b> 轨道上；</li>
 *   <li>反方向（{@code com.kuayueheightfix}）：Hexie 列车 → 跑在 <b>Kuayue</b> 轨道上。</li>
 * </ul>
 *
 * <p>职责边界（必须严格遵守）：</p>
 * <ul>
 *   <li>不修改 Create / Kuayue / Hexie 的原始代码；</li>
 *   <li>只对目标命名空间的轨道做高度补偿，其它轨道保持原行为；</li>
 *   <li>列车迁移基于 Create 原生铁路系统，不做"解散再重组"式伪迁移。</li>
 * </ul>
 */
@Mod(HexieHeightFix.MOD_ID)
public final class HexieHeightFix {

    /** 模组 ID，与 neoforge.mods.toml 中的 modId 保持一致。 */
    public static final String MOD_ID = "heightfix";

    private static final Logger LOGGER = LogUtils.getLogger();

    public HexieHeightFix(IEventBus modEventBus, ModContainer modContainer) {
        // 注册并加载配置（客户端与服务端使用同一份参数，避免联机高度不一致）
        // 两个方向各自一份配置文件，避免同名 key 冲突：
        //   heightfix-hexie-common.toml   正方向
        //   heightfix-kuayue-common.toml  反方向
        TrackHeightConfig.register(modContainer);

        boolean hexie = ModList.get().isLoaded("hexie");
        boolean kuayue = ModList.get().isLoaded("kuayue");

        LOGGER.info("[HeightFix] 已加载（单一 jar，正反两个方向）。同一实例内：hexie={}，kuayue={}，Create 要求 >= 6.0.10。",
                hexie ? "已安装" : "未安装", kuayue ? "已安装" : "未安装");
        if (!hexie) {
            LOGGER.info("[HeightFix] 未检测到 Hexie，正方向（外来列车驶上 Hexie 轨道）的 Mixin 将被跳过。");
        }
        if (!kuayue) {
            LOGGER.info("[HeightFix] 未检测到 Kuayue，反方向（Hexie 列车驶上 Kuayue 轨道）的 Mixin 将被跳过。");
        }

        // 配置值在构造阶段可能尚未加载（ModConfigSpec 会抛异常），此处仅做尽力而为的日志输出
        try {
            LOGGER.info("[HeightFix] 高度补偿参数：enableCompensation={}，offset={} m"
                            + "（hexieRailHeight={}，kuayueRailHeight={}）。",
                    TrackHeightConfig.enabled(),
                    String.format("%.4f", TrackHeightConfig.effectiveOffsetMeters()),
                    String.format("%.4f", TrackHeightConfig.hexieRailHeight()),
                    String.format("%.4f", TrackHeightConfig.kuayueRailHeight()));
        } catch (Throwable notReady) {
            LOGGER.info("[HeightFix] 配置尚未加载完成，补偿参数将在配置就绪后生效"
                    + "（注入点：Hexie CreateRailwayBackend.surfaceHeight）。");
        }

        // 启动自检：注册完成 + 配置加载后，主动调用一次 Hexie 的 surfaceHeight，
        // 把返回值写进日志，使「注入是否生效」不依赖存档里是否恰好有 Hexie 轨道。
        modEventBus.addListener(FMLCommonSetupEvent.class, event -> event.enqueueWork(HeightSelfTest::run));

        // ---------------------------------------------------------------- 反方向模块
        // 同一 jar、同一 ModContainer：反方向（Hexie 列车驶上 Kuayue 轨道）在此接入，
        // 由它自行登记 heightfix-kuayue-common.toml 并挂自己的启动自检。
        KuayueHeightFix.init(modEventBus, modContainer);
    }
}
