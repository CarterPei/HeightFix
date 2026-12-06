package com.hexieheightfix.compat;

import com.mojang.logging.LogUtils;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;

import java.lang.reflect.Method;

/**
 * 启动自检：在注册完成、配置加载后，<b>真实调用一次</b> Hexie 的
 * {@code CreateRailwayBackend.surfaceHeight(TrackMaterial)}，把返回值写进日志。
 *
 * <p>为什么需要它：Mixin 是「目标类被加载时才应用」的，而 {@code surfaceHeight}
 * 只在渲染 / 列车逻辑里被调用。如果存档里没有 Hexie 轨道，日志里就不会出现任何
 * 补偿记录——<b>无法区分「注入没生效」和「本次没触发」</b>。自检用 Create 自带的
 * 标准轨道材质（Hexie 的 DEFINITIONS 里没有它，走 0.75 缺省值）主动调一次，
 * 因此结论与存档内容无关：</p>
 *
 * <pre>
 * 自检输出 0.350000 → Mixin 生效（0.75 - 0.40）
 * 自检输出 0.750000 → Mixin 未生效（再看 offset 是否为 0，区分「配置问题」与「注入问题」）
 * </pre>
 *
 * <p>全程通过反射调用 Create / Hexie 的类，<b>不产生任何编译期依赖</b>
 * （Registrate 的 {@code BlockEntry} 并不在本工程的编译 classpath 上，直接用会编译失败）。</p>
 */
public final class HeightSelfTest {

    private static final Logger LOGGER = LogUtils.getLogger();

    private static final String CREATE_ALL_BLOCKS = "com.simibubi.create.AllBlocks";
    private static final String CREATE_TRACK_MATERIAL = "com.simibubi.create.content.trains.track.TrackMaterial";
    private static final String HEXIE_BACKEND = "willow.train.hexie.compat.create.track.CreateRailwayBackend";

    private HeightSelfTest() {
    }

    /**
     * 执行自检并输出结论。应在 {@code FMLCommonSetupEvent#enqueueWork} 中调用
     * （此时注册表已冻结、配置已加载）。
     */
    public static void run() {
        if (!ModList.get().isLoaded("hexie")) {
            return;
        }
        double offset = HeightCompensation.offsetMeters();
        LOGGER.info("[HeightFix] 自检开始：已解析补偿量 offset={} m", fmt(offset));

        Object material;
        try {
            material = resolveCreateTrackMaterial();
        } catch (Throwable t) {
            LOGGER.warn("[HeightFix] 自检无法取得 Create 标准轨道材质，跳过：{}", t.toString());
            return;
        }

        try {
            Class<?> materialType = Class.forName(CREATE_TRACK_MATERIAL);
            Class<?> backend = Class.forName(HEXIE_BACKEND);
            Method method = backend.getMethod("surfaceHeight", materialType);
            double value = ((Double) method.invoke(null, material)).doubleValue();

            if (offset > 0.0D && Math.abs(value - (0.75D - offset)) < 1.0E-6D) {
                LOGGER.info("[HeightFix] 自检通过：Hexie surfaceHeight = {}（0.75 减去补偿 {} m）",
                        fmt(value), fmt(offset));
            } else if (Math.abs(value - 0.75D) < 1.0E-6D) {
                LOGGER.warn("[HeightFix] 自检未通过：surfaceHeight 仍为 {}，补偿未生效"
                                + "（offset={}；offset 为 0 说明配置未加载或已关闭）",
                        fmt(value), fmt(offset));
            } else {
                LOGGER.info("[HeightFix] 自检结果：surfaceHeight = {}（offset={}）", fmt(value), fmt(offset));
            }
        } catch (Throwable t) {
            LOGGER.warn("[HeightFix] 自检调用 Hexie surfaceHeight 失败：{}", t.toString());
        }
    }

    /**
     * 反射取 Create 标准轨道材质：{@code AllBlocks.TRACK.get().getMaterial()}。
     */
    private static Object resolveCreateTrackMaterial() throws Exception {
        Class<?> allBlocks = Class.forName(CREATE_ALL_BLOCKS);
        Object entry = allBlocks.getField("TRACK").get(null);
        Object block = entry.getClass().getMethod("get").invoke(entry);
        return block.getClass().getMethod("getMaterial").invoke(block);
    }

    private static String fmt(double value) {
        return String.format("%.6f", value);
    }
}
