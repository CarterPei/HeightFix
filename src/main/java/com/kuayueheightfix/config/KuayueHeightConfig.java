package com.kuayueheightfix.config;

import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * KuayueHeightFix 配置。
 *
 * <p>与姊妹模组 HeightFix 的结构保持一致，只把「目标轨道」从 Hexie 换成 Kuayue，
 * 并把高度修正的符号反过来（本模组是<b>压低</b> Hexie 列车，不是抬升外来列车）。</p>
 *
 * <p>配置属于「服务端权威」语义：列车位置由逻辑侧计算，客户端仅做渲染同步。</p>
 */
public final class KuayueHeightConfig {

    private static final String LIFT_CATEGORY = "train_lift";
    private static final String COMPAT_CATEGORY = "track_compat";
    private static final String MEASURED_CATEGORY = "measured_height";
    private static final String MIGRATION_CATEGORY = "migration";

    /** 反方向（Hexie 列车驶上 Kuayue 轨道）的配置文件名。 */
    public static final String FILE_NAME = "heightfix-kuayue-common.toml";

    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();
    private static final ModConfigSpec SPEC;

    // ---- 列车实体高度修正 ----
    private static final ModConfigSpec.BooleanValue LIFT_ENABLED;
    private static final ModConfigSpec.DoubleValue LIFT_METERS;
    private static final ModConfigSpec.IntValue LIFT_EXTRA_PIXELS;
    private static final ModConfigSpec.BooleanValue LIFT_ONLY_HEXIE_BOGEY;

    // ---- 轨道兼容 ----
    private static final ModConfigSpec.ConfigValue<String> TRACK_NAMESPACE;
    private static final ModConfigSpec.BooleanValue RELAX_INCOMPATIBLE;
    private static final ModConfigSpec.BooleanValue EXTEND_PATHFINDING;

    // ---- 实测高度 ----
    private static final ModConfigSpec.DoubleValue HEXIE_RAIL_HEIGHT;
    private static final ModConfigSpec.DoubleValue KUAYUE_RAIL_HEIGHT;

    // ---- 扳手列车迁移 ----
    private static final ModConfigSpec.BooleanValue MIGRATION_ENABLED;
    private static final ModConfigSpec.DoubleValue MIGRATION_RADIUS;

    static {
        // ---------------------------------------------------------------- 轨道兼容
        BUILDER.comment("轨道兼容参数",
                        "本模组解决的是反方向的问题：让 Hexie（CRH 和谐号）的转向架与列车",
                        "能正常行驶在 Kuayue（跨越）的轨道上。")
                .push(COMPAT_CATEGORY);

        TRACK_NAMESPACE = BUILDER
                .comment("目标轨道的命名空间。默认 kuayue。",
                        "判定方式：轨道材质 TrackMaterial.trackType.id 的命名空间与此值相同。",
                        "Hexie 的轨道类型是 hexie:*，Kuayue 是 kuayue:*（standard / ballastless / tieless / meter / guard）。",
                        "若你用了其它命名空间的轨道模组，改这里即可。")
                .define("trackNamespace", "kuayue");

        RELAX_INCOMPATIBLE = BUILDER
                .comment("是否放宽「不兼容轨道」判定。默认 true。",
                        "关闭后 Hexie 列车在 Kuayue 轨道上会被 Create 每 tick 清零速度（表现为「爬行」）。")
                .define("enableCompatibilityRelax", true);

        EXTEND_PATHFINDING = BUILDER
                .comment("是否把 Kuayue 轨道类型并入导航的可寻路集合。默认 true。",
                        "关闭后时刻表 / 自动驾驶无法把 Kuayue 轨道规划进路线，但手动驾驶仍可行驶。")
                .define("enablePathfindingExtension", true);

        BUILDER.pop();

        // ---------------------------------------------------------- 列车实体高度修正
        BUILDER.comment("列车实体高度修正参数（单位：米）",
                        "Hexie 的钢轨是自定义模型，顶面在方块内 0.75；Kuayue 是 0.375。",
                        "Create 的列车位置只由轨道曲线决定、不随轨道模型变化，",
                        "因此为 0.75 钢轨设计的 Hexie 列车在 Kuayue 轨道上会「悬空」0.375 格。",
                        "本段通过压低列车实体来对齐，不改轨道方块、转向架与存档数据。")
                .push(LIFT_CATEGORY);

        LIFT_ENABLED = BUILDER
                .comment("是否启用列车实体高度修正。关闭后不做任何实体位置修改。")
                .define("enableEntityLift", true);

        LIFT_METERS = BUILDER
                .comment("高度修正量（米）。默认 -0.375（负值 = 压低）。",
                        "推导：Kuayue 钢轨 0.375 - Hexie 钢轨 0.75 = -0.375。",
                        "注意：这是几何推导值（Kuayue 钢轨 0.375 - Hexie 钢轨 0.75），与 Hexie 列车自身的定位方式有关。",
                        "若游戏内视觉不符（仍悬空 → 继续减小；反而陷进钢轨 → 改为正数），",
                        "按 0.01 步进调整本值，或用 extraLiftPixels 按像素微调。")
                .defineInRange("entityLiftMeters", -0.375, -1.0, 1.0);

        LIFT_EXTRA_PIXELS = BUILDER
                .comment("在上述值之外额外调整的像素数（1 像素 = 1/16 方块 = 0.0625 米）。默认 0。",
                        "实际修正量 = entityLiftMeters + extraLiftPixels / 16。",
                        "正值 = 抬高，负值 = 压低；范围 -16 ~ 16。")
                .defineInRange("extraLiftPixels", 0, -16, 16);

        LIFT_ONLY_HEXIE_BOGEY = BUILDER
                .comment("是否只修正「Hexie 转向架」的列车。默认 true，强烈建议保持。",
                        "true：只压低转向架 style 命名空间为 hexie 的车厢。",
                        "Create / Kuayue 自家转向架本来就和 Kuayue 钢轨对齐，压低反而会陷进钢轨。",
                        "false：所有行驶在 Kuayue 轨道上的车厢都压低（仅用于排查，不建议日常使用）。")
                .define("onlyHexieBogey", true);

        BUILDER.pop();

        // ---------------------------------------------------------------- 实测高度
        BUILDER.comment("两条轨道的实测高度（米），仅用于启动自检与告警，不参与实际计算。")
                .push(MEASURED_CATEGORY);

        HEXIE_RAIL_HEIGHT = BUILDER
                .comment("Hexie 轨道地面至钢轨顶部的实测高度。默认 0.75（= 3/4 方块）。")
                .defineInRange("hexieRailHeight", 0.75, 0.0, 16.0);

        KUAYUE_RAIL_HEIGHT = BUILDER
                .comment("Kuayue 轨道地面至钢轨顶部的实测高度。默认 0.375（= 3/8 方块）。")
                .defineInRange("kuayueRailHeight", 0.375, 0.0, 16.0);

        BUILDER.pop();

        // ---------------------------------------------------------------- 扳手列车迁移
        BUILDER.comment("扳手列车迁移参数",
                        "用法：潜行 + 用 Create 扳手右键一条 Kuayue 轨道，把附近（或你正骑乘）的列车",
                        "迁移到这条轨道所属的铁路网络。典型场景：把 Hexie 列车从 hexie 网络搬到 kuayue 网络。",
                        "迁移复用 Create 原生的 TrainRelocator.relocate：不改车厢、不生成新列车，",
                        "且它先反向铺设整列车做碰撞校验，校验不过就完全不动列车。",
                        "与原版不冲突：原版两步式迁移（先右键车厢）进行中时本功能自动让路。")
                .push(MIGRATION_CATEGORY);

        MIGRATION_ENABLED = BUILDER
                .comment("是否启用扳手列车迁移。默认 true。")
                .define("enableWrenchMigration", true);

        MIGRATION_RADIUS = BUILDER
                .comment("搜索目标列车的半径（格）。默认 24，与 Create 原版迁移的距离上限一致。",
                        "优先级：玩家正骑乘的车厢 > 该半径内最近的列车。")
                .defineInRange("migrationRadius", 24.0D, 4.0D, 64.0D);

        BUILDER.pop();

        SPEC = BUILDER.build();
    }

    private KuayueHeightConfig() {
    }

    /**
     * 注册配置。
     *
     * <p><b>必须显式指定文件名：</b>合并后正反两个方向共用一个 modId（{@code heightfix}），
     * 默认命名会与正方向的配置撞在 {@code heightfix-common.toml} 上。</p>
     */
    public static void register(ModContainer container) {
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.COMMON, SPEC, FILE_NAME);
    }

    public static ModConfigSpec spec() {
        return SPEC;
    }

    // ------------------------------------------------------------------ 轨道兼容
    /** 目标轨道命名空间（默认 {@code kuayue}）。配置未就绪时回退为默认值。 */
    public static String trackNamespace() {
        try {
            String value = TRACK_NAMESPACE.get();
            return value == null || value.isBlank() ? "kuayue" : value.trim();
        } catch (Throwable notReady) {
            return "kuayue";
        }
    }

    public static boolean relaxIncompatible() {
        try {
            return RELAX_INCOMPATIBLE.get();
        } catch (Throwable notReady) {
            return true;
        }
    }

    public static boolean extendPathfinding() {
        try {
            return EXTEND_PATHFINDING.get();
        } catch (Throwable notReady) {
            return true;
        }
    }

    // ------------------------------------------------------------------ 高度修正
    public static boolean entityLiftEnabled() {
        try {
            return LIFT_ENABLED.get();
        } catch (Throwable notReady) {
            return true;
        }
    }

    public static double entityLiftMeters() {
        return LIFT_METERS.get();
    }

    public static int extraLiftPixels() {
        return LIFT_EXTRA_PIXELS.get();
    }

    public static boolean onlyHexieBogey() {
        try {
            return LIFT_ONLY_HEXIE_BOGEY.get();
        } catch (Throwable notReady) {
            return true;
        }
    }

    // ------------------------------------------------------------------ 实测高度
    public static double hexieRailHeight() {
        return HEXIE_RAIL_HEIGHT.get();
    }

    public static double kuayueRailHeight() {
        return KUAYUE_RAIL_HEIGHT.get();
    }

    // ------------------------------------------------------------------ 扳手迁移
    /** 是否启用扳手列车迁移（潜行 + 扳手右键 Kuayue 轨道）。 */
    public static boolean wrenchMigrationEnabled() {
        try {
            return MIGRATION_ENABLED.get();
        } catch (Throwable notReady) {
            return true;
        }
    }

    /** 搜索目标列车的半径（格）。 */
    public static double migrationRadius() {
        try {
            return MIGRATION_RADIUS.get();
        } catch (Throwable notReady) {
            return 24.0D;
        }
    }
}
