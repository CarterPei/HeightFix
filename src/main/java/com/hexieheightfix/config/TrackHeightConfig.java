package com.hexieheightfix.config;

import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.apache.commons.lang3.tuple.Pair;

public final class TrackHeightConfig {

    private static final String CATEGORY = "track_height";
    private static final String LIFT_CATEGORY = "train_lift";
    private static final String MIGRATION_CATEGORY = "migration";

    public static final String FILE_NAME = "heightfix-hexie-common.toml";

    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();
    private static final ModConfigSpec SPEC;

    private static final ModConfigSpec.BooleanValue ENABLED;
    private static final ModConfigSpec.DoubleValue HEXIE_RAIL_HEIGHT;
    private static final ModConfigSpec.DoubleValue KUAYUE_RAIL_HEIGHT;
    private static final ModConfigSpec.DoubleValue MEASUREMENT_TOLERANCE;

    private static final ModConfigSpec.DoubleValue OFFSET_METERS;

    private static final ModConfigSpec.BooleanValue LIFT_ENABLED;
    private static final ModConfigSpec.DoubleValue LIFT_METERS;
    private static final ModConfigSpec.IntValue LIFT_EXTRA_PIXELS;
    private static final ModConfigSpec.BooleanValue LIFT_ONLY_FOREIGN_BOGEY;

    private static final ModConfigSpec.BooleanValue MIGRATION_ENABLED;
    private static final ModConfigSpec.DoubleValue MIGRATION_RADIUS;

    static {
        BUILDER.comment("轨道高度兼容参数（单位：米）").push(CATEGORY);

        ENABLED = BUILDER
                .comment("是否启用 Hexie 钢轨表面高度补偿（surfaceHeight / heightIncrease 路线）。",
                        "默认 false：该路线经实测对轨道外观无影响（见 README 2.5），",
                        "且会连带影响 Create 轨道，仅保留作实验开关。",
                        "真正用于对齐视觉效果的是下方 train_lift 段的「抬升列车实体」。")
                .define("enableCompensation", false);

        HEXIE_RAIL_HEIGHT = BUILDER
                .comment("Hexie 轨道地面至钢轨顶部的实测高度（米）。默认 0.75。")
                .defineInRange("hexieRailHeight", 0.75, 0.0, 16.0);

        KUAYUE_RAIL_HEIGHT = BUILDER
                .comment("Kuayue 轨道地面至钢轨顶部的实测高度（米）。默认 0.375（= 3/8 方块，实测值）。",
                        "Create/Kuayue 列车在该轨道上视觉正常，因此它同时是「列车应当与钢轨齐平」的基准高度。")
                .defineInRange("kuayueRailHeight", 0.375, 0.0, 16.0);

        MEASUREMENT_TOLERANCE = BUILDER
                .comment("测量误差（米）。默认 0.05。用于容错判断，避免在边界处误判轨道类型。")
                .defineInRange("measurementTolerance", 0.05, 0.0, 1.0);

        OFFSET_METERS = BUILDER
                .comment("两种轨道之间的理论高度差（米）。默认 0.375（= 0.75 - 0.375）。",
                        "该值通常应与 (hexieRailHeight - kuayueRailHeight) 一致；",
                        "若用户手动修改了上方两个高度，请同步修改本值，",
                        "或使用 offsetMetersAuto() 自动计算。")
                .defineInRange("offsetMeters", 0.375, -16.0, 16.0);

        BUILDER.pop();

        BUILDER.comment("列车实体抬升参数（单位：米）",
                        "Hexie 轨道的钢轨是自定义 OBJ 模型，钢轨顶面比方块内标准高度更高，",
                        "而 Create 列车的位置由轨道曲线决定、不随轨道模型变化，",
                        "于是外来（Create/Kuayue）转向架在 Hexie 轨道上会视觉「陷进」钢轨。",
                        "本段通过抬升列车实体本身来对齐，不影响轨道方块、转向架与存档数据。")
                .push(LIFT_CATEGORY);

        LIFT_ENABLED = BUILDER
                .comment("是否启用列车实体抬升。关闭后不做任何实体位置修改。")
                .define("enableEntityLift", true);

        LIFT_METERS = BUILDER
                .comment("抬升高度（米）。默认 0.375，应等于 hexieRailHeight - kuayueRailHeight。",
                        "实测依据（v0.3.2）：Hexie 轨道地面至钢轨顶面 = 3/4 方块 = 0.75，",
                        "Kuayue = 3/8 方块 = 0.375；Create 列车在 Kuayue 轨道上视觉正常，",
                        "故外来转向架在 Hexie 轨道上的下沉量 = 0.75 - 0.375 = 0.375。",
                        "（v0.3.0/0.3.1 曾用 0.1574，取自 Hexie OBJ 顶点 0.5 与 Create 模型 0.3426 之差，",
                        "只覆盖了一部分实际下沉，实测表现为「仍轻微陷进钢轨」。）",
                        "若游戏内视觉仍偏低/偏高，按 0.01 步进微调本值即可。")
                .defineInRange("entityLiftMeters", 0.375, -0.5, 0.5);

        LIFT_EXTRA_PIXELS = BUILDER
                .comment("在上述高度差之外，再额外抬升的像素数（1 像素 = 1/16 方块 = 0.0625 米）。默认 1。",
                        "实际抬升量 = entityLiftMeters + extraLiftPixels / 16。",
                        "默认值下：0.375 + 1/16 = 0.4375 米（7 像素）。",
                        "用途：实测发现「按高度差抬升后仍差一点点」时，按像素微调比改小数更直观。",
                        "范围 -16 ~ 16，负值即下压。")
                .defineInRange("extraLiftPixels", 1, -16, 16);

        LIFT_ONLY_FOREIGN_BOGEY = BUILDER
                .comment("是否只抬升非 Hexie 转向架的车厢。默认 true。",
                        "true：Hexie 自己的车（转向架 style 命名空间为 hexie）保持原位，",
                        "只抬 Create / Kuayue 等外来转向架的车厢。",
                        "false：所有车厢都抬升（若发现 Hexie 自己的车也对不齐可改此项）。")
                .define("onlyForeignBogey", true);

        BUILDER.pop();

        BUILDER.comment("扳手列车迁移参数",
                        "用法：潜行 + 用 Create 扳手右键一条 Hexie 轨道，"
                        + "把附近（或你正骑乘）的列车迁移到这条轨道所属的铁路网络。",
                        "迁移复用 Create 原生的 TrainRelocator.relocate：不改车厢、不生成新列车，",
                        "且它先反向铺设整列车做碰撞校验，校验不过就完全不动列车。",
                        "与原版不冲突：原版两步式迁移（先右键车厢）进行中时本功能自动让路。")
                .push(MIGRATION_CATEGORY);

        MIGRATION_ENABLED = BUILDER
                .comment("是否启用扳手列车迁移。默认 true。",
                        "关闭后潜行 + 扳手右键 Hexie 轨道不会有任何反应。")
                .define("enableWrenchMigration", true);

        MIGRATION_RADIUS = BUILDER
                .comment("搜索目标列车的半径（格）。默认 24，与 Create 原版迁移的距离上限一致。",
                        "优先级：玩家正骑乘的车厢 > 该半径内最近的列车。",
                        "若你有多列车停在一起，建议先坐上要迁移的那列，避免搬错。")
                .defineInRange("migrationRadius", 24.0D, 4.0D, 64.0D);

        BUILDER.pop();

        SPEC = BUILDER.build();
    }

    private TrackHeightConfig() {
    }

    public static void register(ModContainer container) {
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.COMMON, SPEC, FILE_NAME);
    }

    public static boolean enabled() {
        return ENABLED.get();
    }

    public static double hexieRailHeight() {
        return HEXIE_RAIL_HEIGHT.get();
    }

    public static double kuayueRailHeight() {
        return KUAYUE_RAIL_HEIGHT.get();
    }

    public static double measurementTolerance() {
        return MEASUREMENT_TOLERANCE.get();
    }

    public static double offsetMetersConfigured() {
        return OFFSET_METERS.get();
    }

    public static double offsetMetersAuto() {
        return hexieRailHeight() - kuayueRailHeight();
    }

    public static double effectiveOffsetMeters() {
        double configured = offsetMetersConfigured();
        double auto = offsetMetersAuto();
        if (Math.abs(configured - auto) > measurementTolerance()) {

            return auto;
        }
        return configured;
    }

    public static ModConfigSpec spec() {
        return SPEC;
    }

    public static boolean entityLiftEnabled() {
        return LIFT_ENABLED.get();
    }

    public static double entityLiftMeters() {
        return LIFT_METERS.get();
    }

    public static int extraLiftPixels() {
        return LIFT_EXTRA_PIXELS.get();
    }

    public static boolean onlyForeignBogey() {
        return LIFT_ONLY_FOREIGN_BOGEY.get();
    }

    public static boolean wrenchMigrationEnabled() {
        try {
            return MIGRATION_ENABLED.get();
        } catch (Throwable notReady) {
            return true;
        }
    }

    public static double migrationRadius() {
        try {
            return MIGRATION_RADIUS.get();
        } catch (Throwable notReady) {
            return 24.0D;
        }
    }
}
