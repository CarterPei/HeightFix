package com.hexieheightfix.compat;

import com.mojang.logging.LogUtils;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;

import java.lang.reflect.Method;

public final class HeightSelfTest {

    private static final Logger LOGGER = LogUtils.getLogger();

    private static final String CREATE_ALL_BLOCKS = "com.simibubi.create.AllBlocks";
    private static final String CREATE_TRACK_MATERIAL = "com.simibubi.create.content.trains.track.TrackMaterial";
    private static final String HEXIE_BACKEND = "willow.train.hexie.compat.create.track.CreateRailwayBackend";

    private HeightSelfTest() {
    }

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
