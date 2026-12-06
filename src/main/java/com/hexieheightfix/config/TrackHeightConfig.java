package com.hexieheightfix.config;

import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.apache.commons.lang3.tuple.Pair;

/**
 * 轨道高度配置。
 *
 * <p>对外统一使用「米」作为单位，内部计算时再根据 Create 实际的单位体系进行转换。
 * 补偿方向与正负号在此处集中定义，避免在多个环节重复应用同一偏移量。</p>
 *
 * <p>同步策略：本配置属于 <b>服务端权威 + 客户端同步</b> 语义。
 * 由于轨道高度/列车网络是逻辑侧（服务端）数据，实际生效值以服务端为准；
 * 客户端仅用于渲染显示一致性，联机时读取服务端下发的同一份数值。
 * 本骨架先用 COMMON 配置类型承载（NeoForge 的 COMMON 会在服务端与客户端各自加载，
 * 但会以服务端值参与同步逻辑），待接入 Create 实际同步管道后可在
 * {@code onConfigReload} 里做二次下发。</p>
 */
public final class TrackHeightConfig {

    private static final String CATEGORY = "track_height";
    private static final String LIFT_CATEGORY = "train_lift";
    private static final String MIGRATION_CATEGORY = "migration";

    /** 正方向（外来列车驶上 Hexie 轨道）的配置文件名。 */
    public static final String FILE_NAME = "heightfix-hexie-common.toml";

    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();
    private static final ModConfigSpec SPEC;

    // 高度参数（单位：米）
    private static final ModConfigSpec.BooleanValue ENABLED;
    private static final ModConfigSpec.DoubleValue HEXIE_RAIL_HEIGHT;
    private static final ModConfigSpec.DoubleValue KUAYUE_RAIL_HEIGHT;
    private static final ModConfigSpec.DoubleValue MEASUREMENT_TOLERANCE;
    // 理论高度差（由两个高度自动推导的派生值，不单独作为可写配置，见 offsetMeters()）
    private static final ModConfigSpec.DoubleValue OFFSET_METERS;

    // 列车实体抬升参数（单位：米）
    private static final ModConfigSpec.BooleanValue LIFT_ENABLED;
    private static final ModConfigSpec.DoubleValue LIFT_METERS;
    private static final ModConfigSpec.IntValue LIFT_EXTRA_PIXELS;
    private static final ModConfigSpec.BooleanValue LIFT_ONLY_FOREIGN_BOGEY;

    // 扳手列车迁移参数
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

        // ---------------------------------------------------------------- 列车实体抬升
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

        // ---------------------------------------------------------------- 扳手列车迁移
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

    /**
     * 注册配置。
     *
     * <p><b>必须显式指定文件名：</b>合并后正反两个方向共用一个 modId（{@code heightfix}），
     * 若都用默认命名，两份 COMMON 配置会同时落到 {@code heightfix-common.toml} 上互相覆盖。
     * 依据：{@code ConfigTracker.defaultConfigName()} 的格式是 {@code %s-%s.toml}（modId + type.extension），
     * 而 {@code ModContainer.registerConfig(type, spec, fileName)} 会把这个名字原样使用。</p>
     */
    public static void register(ModContainer container) {
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.COMMON, SPEC, FILE_NAME);
    }

    /** 是否启用高度补偿。 */
    public static boolean enabled() {
        return ENABLED.get();
    }

    /** Hexie 轨道实测高度（米）。 */
    public static double hexieRailHeight() {
        return HEXIE_RAIL_HEIGHT.get();
    }

    /** Kuayue 轨道实测高度（米）。 */
    public static double kuayueRailHeight() {
        return KUAYUE_RAIL_HEIGHT.get();
    }

    /** 测量误差（米）。 */
    public static double measurementTolerance() {
        return MEASUREMENT_TOLERANCE.get();
    }

    /** 手动配置的理论高度差（米）。 */
    public static double offsetMetersConfigured() {
        return OFFSET_METERS.get();
    }

    /**
     * 由两个实测高度自动推导的高度差（米）。
     * <p>约定：补偿量 = hexieRailHeight - kuayueRailHeight，即把 Hexie 轨道"降低"到
     * 与 Kuayue 一致所需的负向偏移（正负号由调用方统一约定，见 {@link TrackHeightHelper}）。</p>
     */
    public static double offsetMetersAuto() {
        return hexieRailHeight() - kuayueRailHeight();
    }

    /**
     * 取最终生效的高度差（米）。
     * <p>默认信任用户手动配置值；若用户未特别调整而两者显著不一致，则以自动推导值为准并记录告警。</p>
     */
    public static double effectiveOffsetMeters() {
        double configured = offsetMetersConfigured();
        double auto = offsetMetersAuto();
        if (Math.abs(configured - auto) > measurementTolerance()) {
            // 配置值与实测高度差明显不一致：以自动推导为准，避免正负号/方向错误
            return auto;
        }
        return configured;
    }

    public static ModConfigSpec spec() {
        return SPEC;
    }

    // ------------------------------------------------------------------ 列车抬升
    /** 是否启用列车实体抬升。 */
    public static boolean entityLiftEnabled() {
        return LIFT_ENABLED.get();
    }

    /** 列车实体抬升高度（米）。 */
    public static double entityLiftMeters() {
        return LIFT_METERS.get();
    }

    /** 在高度差之外额外抬升的像素数（1 像素 = 1/16 方块）。 */
    public static int extraLiftPixels() {
        return LIFT_EXTRA_PIXELS.get();
    }

    /** 是否只抬升非 Hexie 转向架的车厢。 */
    public static boolean onlyForeignBogey() {
        return LIFT_ONLY_FOREIGN_BOGEY.get();
    }

    // ------------------------------------------------------------------ 扳手迁移
    /** 是否启用扳手列车迁移（潜行 + 扳手右键 Hexie 轨道）。 */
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
