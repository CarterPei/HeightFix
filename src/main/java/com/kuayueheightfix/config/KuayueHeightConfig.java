package com.kuayueheightfix.config;

import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 反向模块配置（Hexie 列车 → Kuayue 轨道）。
 *
 * <p>与正向模块共用一个 modId，因此必须显式指定文件名，否则两份 COMMON 配置会撞在
 * {@code heightfix-common.toml} 上（{@code ConfigTracker} 重复即抛异常）。</p>
 */
public final class KuayueHeightConfig {

    public static final String FILE_NAME = "heightfix-kuayue-common.toml";

    private static final String COMPAT_CATEGORY = "track_compat";
    private static final String LIFT_CATEGORY = "train_lift";
    private static final String MEASURED_CATEGORY = "measured_height";
    private static final String MIGRATION_CATEGORY = "migration";
    private static final String BRIDGE_CATEGORY = "bridge";
    private static final String DEBUG_CATEGORY = "debug";

    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();
    private static final ModConfigSpec SPEC;

    private static final ModConfigSpec.ConfigValue<String> TRACK_NAMESPACE;
    private static final ModConfigSpec.ConfigValue<List<? extends String>> EXCLUDED_TRACK_TYPES;
    private static final ModConfigSpec.BooleanValue RELAX_INCOMPATIBLE;
    private static final ModConfigSpec.BooleanValue EXTEND_PATHFINDING;

    private static final ModConfigSpec.BooleanValue LIFT_ENABLED;
    private static final ModConfigSpec.DoubleValue LIFT_METERS;
    private static final ModConfigSpec.IntValue LIFT_EXTRA_PIXELS;
    private static final ModConfigSpec.BooleanValue LIFT_ONLY_HEXIE_BOGEY;

    private static final ModConfigSpec.DoubleValue HEXIE_RAIL_HEIGHT;
    private static final ModConfigSpec.DoubleValue KUAYUE_RAIL_HEIGHT;

    private static final ModConfigSpec.BooleanValue MIGRATION_ENABLED;
    private static final ModConfigSpec.BooleanValue BLOCK_HEXIE_VEHICLE;
    private static final ModConfigSpec.DoubleValue MIGRATION_RADIUS;

    private static final ModConfigSpec.BooleanValue BRIDGE_ENABLED;
    private static final ModConfigSpec.BooleanValue BRIDGE_BOGEY_TRAVEL;
    private static final ModConfigSpec.BooleanValue BRIDGE_SUPPRESS_LIFT;
    private static final ModConfigSpec.BooleanValue BRIDGE_RELAX_SEAM;
    private static final ModConfigSpec.DoubleValue BRIDGE_COUPLER_TOLERANCE;

    private static final ModConfigSpec.BooleanValue ROUTE_DIAGNOSTICS;

    private static final AtomicInteger REVISION = new AtomicInteger();

    static {
        BUILDER.comment("轨道兼容参数",
                        "反向模块：让 Hexie（CRH）的转向架与列车能行驶在 Kuayue（跨越）轨道上。")
                .push(COMPAT_CATEGORY);

        TRACK_NAMESPACE = BUILDER
                .comment("目标轨道的命名空间，默认 kuayue。",
                        "判定依据是 TrackMaterial.trackType.id 的命名空间（与方块注册名无关）。",
                        "Kuayue 1.0.3pa 注册的轨道类型：kuayue:standard / tieless / ballastless / meter / guard。")
                .define("trackNamespace", "kuayue");

        EXCLUDED_TRACK_TYPES = BUILDER
                .comment("不纳入兼容范围的目标轨道类型（完整 id）。",
                        "默认排除 kuayue:meter —— 米轨轨距与 Hexie 转向架不匹配，",
                        "且 Kuayue 对 meter 声明的轨道模型偏移（0.525）与其余四种（0.755）不同，",
                        "会同时影响高度补偿与寻路准确性。",
                        "其余四种默认视为可行驶；若实测某类型不可用，把它加进这个列表即可。")
                .defineList("excludedTrackTypes", List.of("kuayue:meter"),
                        o -> o instanceof String s && s.contains(":"));

        RELAX_INCOMPATIBLE = BUILDER
                .comment("是否放宽「不兼容轨道」判定。默认 true。",
                        "只对「被判不兼容的端确实压在目标轨道上」的车厢生效，未知状态一律保持原生结果。")
                .define("enableCompatibilityRelax", true);

        EXTEND_PATHFINDING = BUILDER
                .comment("是否把目标轨道类型并入导航的可寻路集合。默认 true。",
                        "只对 Hexie 转向架生效，不扩大到 Create / Kuayue 自家转向架。")
                .define("enablePathfindingExtension", true);

        BUILDER.pop();

        BUILDER.comment("列车实体高度修正参数（单位：米）",
                        "Create 的列车位置只由轨道曲线决定，不读取轨道模型；",
                        "Hexie 钢轨顶面约 0.75 格，Kuayue 约 0.375 格，因此 Hexie 列车在 Kuayue 轨道上高度不匹配。",
                        "本段只压低「两端都在目标轨道上、且两端转向架都属于 Hexie」的车厢。")
                .push(LIFT_CATEGORY);

        LIFT_ENABLED = BUILDER
                .comment("是否启用列车实体高度修正。关闭后不修改任何实体位置。")
                .define("enableEntityLift", true);

        LIFT_METERS = BUILDER
                .comment("高度修正量（米）。默认 -0.375，负值 = 压低。",
                        "该值是几何推导（Kuayue 0.375 - Hexie 0.75），尚未在本方向实机测量。",
                        "若游戏内仍悬空则继续减小；若反而陷进钢轨则改为正值。可按 0.01 步进调整。")
                .defineInRange("entityLiftMeters", -0.375, -1.0, 1.0);

        LIFT_EXTRA_PIXELS = BUILDER
                .comment("在 entityLiftMeters 之外额外调整的像素数（1 像素 = 1/16 格 = 0.0625 米）。默认 0。")
                .defineInRange("extraLiftPixels", 0, -16, 16);

        LIFT_ONLY_HEXIE_BOGEY = BUILDER
                .comment("是否只修正 Hexie 转向架的车厢。默认 true，强烈建议保持。",
                        "false 仅用于排查问题，会让 Create / Kuayue 自家转向架也被压低。")
                .define("onlyHexieBogey", true);

        BUILDER.pop();

        BUILDER.comment("两条轨道的参考高度（米），仅用于启动日志与一致性告警，不参与实际计算。")
                .push(MEASURED_CATEGORY);

        HEXIE_RAIL_HEIGHT = BUILDER
                .comment("Hexie 轨道地面至钢轨顶部的高度。默认 0.75。")
                .defineInRange("hexieRailHeight", 0.75, 0.0, 16.0);

        KUAYUE_RAIL_HEIGHT = BUILDER
                .comment("Kuayue 轨道地面至钢轨顶部的高度。默认 0.375。")
                .defineInRange("kuayueRailHeight", 0.375, 0.0, 16.0);

        BUILDER.pop();

        BUILDER.comment("扳手列车迁移参数",
                        "用法：潜行 + Create 扳手右键一条 Kuayue 轨道，把附近或正骑乘的列车迁移到该网络。",
                        "迁移复用 Create 原生 TrainRelocator.relocate，不改车厢、不生成新列车；",
                        "它先反向铺设整列车做碰撞校验，校验不过就完全不动列车。")
                .push(MIGRATION_CATEGORY);

        MIGRATION_ENABLED = BUILDER
                .comment("是否启用扳手列车迁移。默认 true。")
                .define("enableWrenchMigration", true);

        BLOCK_HEXIE_VEHICLE = BUILDER
                .comment("是否拦截「把 Hexie 自研车辆迁到非 Hexie 轨道」。默认 false（桥接已开启）。",
                        "旧版本（未桥接）必须拦截：Create 的 TrainRelocator 只改 Create 侧数据，Hexie 车辆层随后",
                        "无法重绑路线（日志：Selected track edge changed; route must be rebound），实体停在原地，",
                        "玩家却收到「迁移成功」。",
                        "本版本已用 [bridge] 三处注入打通 Hexie 的材质表 / 轨面高度 / 转向架白名单，",
                        "迁移应当真实生效，因此默认不拦截；若仍出现「提示成功但不动」，把它改回 true 可恢复拦截。")
                .define("blockHexieVehicleRelocation", false);

        MIGRATION_RADIUS = BUILDER
                .comment("搜索目标列车的半径（格）。默认 24。")
                .defineInRange("migrationRadius", 24.0D, 4.0D, 64.0D);

        BUILDER.pop();

        BUILDER.comment("Hexie 路线桥接（Hexie 车辆真正驶上 Kuayue 轨道的开关）",
                        "Hexie 的车辆位置由它自己的 CreateRouteBinding + 几何驱动，而它只认自己注册的材质：",
                        "1) CreateRailwayBackend.supports 只查 DEFINITIONS（自家材质表）；",
                        "2) surfaceHeight 对未知材质返回 0.75（Hexie 轨面高度，比 Kuayue 高 0.375）；",
                        "3) BogeyRailwayRegistry.allows 用转向架白名单卡住外来材质。",
                        "本段用三处 Mixin 注入绕开上述限制 —— 不修改 Hexie 的源文件与 jar，只在运行时拦截。",
                        "关闭 enabled 后三处全部退回原生行为。")
                .push(BRIDGE_CATEGORY);

        BRIDGE_ENABLED = BUILDER
                .comment("是否启用路线桥接。默认 true。",
                        "只对 trackNamespace 下的轨道生效，且排除 excludedTrackTypes 中的类型。",
                        "Hexie 升级导致方法签名变化时，桥接会自动跳过并留日志，不会崩溃。")
                .define("enabled", true);

        BRIDGE_BOGEY_TRAVEL = BUILDER
                .comment("是否放行转向架白名单。默认 true。",
                        "对应 BogeyRailwayRegistry.allows：Hexie 转向架若被限定只能走某些铁路，",
                        "该项使其在目标轨道上同样可通行。关闭后运动层会抛 ConstraintFailure，车辆无法移动。")
                .define("allowBogeyTravel", true);

        BRIDGE_SUPPRESS_LIFT = BUILDER
                .comment("桥接开启时是否停用实体压低。默认 true。",
                        "几何已按目标轨道轨面高度（kuayueRailHeight）铺轨，再压低 -0.375 会重复修正。",
                        "若实机发现 Hexie 车辆明显悬空且日志显示桥接已生效，把它设为 false 可恢复压低。")
                .define("suppressEntityLift", true);

        BRIDGE_RELAX_SEAM = BUILDER
                .comment("是否容忍接缝处的轨面高度台阶。默认 true。",
                        "Hexie 的 TrackRoute.measure 用三维距离校验相邻段端点，容差 1e-4。",
                        "Hexie 轨面 0.75、目标轨道 0.375，接缝处天然相差 0.375，跨材质路线会被判为",
                        "\"Disconnected route\" 并抛 IllegalArgumentException，服务器 tick 崩溃。",
                        "开启后该项改用水平（x/z）距离判断连续性：水平真断裂仍然抛错，只有垂直台阶被容忍。",
                        "设为 false 可恢复原生三维判定（跨材质时刻表会再次崩溃）。")
                .define("relaxSeamContinuity", true);

        BRIDGE_COUPLER_TOLERANCE = BUILDER
                .comment("刚性车厢「车钩闭合」的残差容限（米）。默认 0.05。",
                        "Hexie 的 RigidCarriageSolver.coupledShape 用三维长度闭合车钩，要求残差 <= 1e-8；",
                        "跨材质接缝存在 0.375 高差，三维斜距恒大于平面设计长度，最优残差约 1.8 cm，",
                        "于是每次运动更新抛 ConstraintFailure: Could not close directed coupler length，",
                        "表现为驾驶台推手柄但车不动。",
                        "该项把接受阈值放到此处取值；设为 0 表示保持原生 1e-8（跨材质时车不会动）。")
                .defineInRange("couplerResidualTolerance", 0.05D, 0.0D, 0.5D);

        BUILDER.pop();

        BUILDER.comment("诊断日志",
                        "只读探针，不改变任何判定结果。")
                .push(DEBUG_CATEGORY);

        ROUTE_DIAGNOSTICS = BUILDER
                .comment("输出时刻表 / 自动驾驶的路线诊断。默认 true（实验版）。",
                        "内容：Create 的 Navigation.search 结果与 findPathTo 是否返回路线，",
                        "同一列车 2 秒内只打印一次。定位完成后可关闭。")
                .define("logRouteDiagnostics", true);

        BUILDER.pop();

        SPEC = BUILDER.build();
    }

    private KuayueHeightConfig() {
    }

    public static void register(ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, SPEC, FILE_NAME);
    }

    public static ModConfigSpec spec() {
        return SPEC;
    }

    /** 配置代次。配置加载/重载后自增，用于让轨道类型缓存与高度缓存失效。 */
    public static int revision() {
        return REVISION.get();
    }

    public static void bumpRevision() {
        REVISION.incrementAndGet();
    }

    public static String trackNamespace() {
        try {
            String value = TRACK_NAMESPACE.get();
            return value == null || value.isBlank() ? "kuayue" : value.trim();
        } catch (IllegalStateException notReady) {
            return "kuayue";
        }
    }

    public static boolean isTrackTypeExcluded(String fullId) {
        try {
            for (String entry : EXCLUDED_TRACK_TYPES.get()) {
                if (entry != null && entry.trim().equals(fullId)) {
                    return true;
                }
            }
        } catch (IllegalStateException notReady) {
            return false;
        }
        return false;
    }

    public static boolean relaxIncompatible() {
        try {
            return RELAX_INCOMPATIBLE.get();
        } catch (IllegalStateException notReady) {
            return true;
        }
    }

    public static boolean extendPathfinding() {
        try {
            return EXTEND_PATHFINDING.get();
        } catch (IllegalStateException notReady) {
            return true;
        }
    }

    public static boolean entityLiftEnabled() {
        try {
            return LIFT_ENABLED.get();
        } catch (IllegalStateException notReady) {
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
        } catch (IllegalStateException notReady) {
            return true;
        }
    }

    public static double hexieRailHeight() {
        return HEXIE_RAIL_HEIGHT.get();
    }

    public static double kuayueRailHeight() {
        return KUAYUE_RAIL_HEIGHT.get();
    }

    public static boolean wrenchMigrationEnabled() {
        try {
            return MIGRATION_ENABLED.get();
        } catch (IllegalStateException notReady) {
            return true;
        }
    }

    public static double migrationRadius() {
        try {
            return MIGRATION_RADIUS.get();
        } catch (IllegalStateException notReady) {
            return 24.0D;
        }
    }

    public static boolean blockHexieVehicleRelocation() {
        try {
            return BLOCK_HEXIE_VEHICLE.get();
        } catch (IllegalStateException notReady) {
            return false;
        }
    }

    /** 排除的轨道类型（完整 id），桥接层每次判定都要用，避免热点路径反复反射读配置。 */
    public static java.util.Set<String> excludedTrackTypes() {
        java.util.Set<String> result = new java.util.LinkedHashSet<>();
        for (String entry : EXCLUDED_TRACK_TYPES.get()) {
            if (entry != null && !entry.isBlank()) {
                result.add(entry.trim());
            }
        }
        return result;
    }

    public static boolean bridgeEnabled() {
        try {
            return BRIDGE_ENABLED.get();
        } catch (IllegalStateException notReady) {
            return true;
        }
    }

    public static boolean bridgeAllowsBogeyTravel() {
        try {
            return BRIDGE_BOGEY_TRAVEL.get();
        } catch (IllegalStateException notReady) {
            return true;
        }
    }

    public static boolean routeDiagnostics() {
        try {
            return ROUTE_DIAGNOSTICS.get();
        } catch (IllegalStateException notReady) {
            return true;
        }
    }

    public static boolean bridgeRelaxesSeam() {
        try {
            return BRIDGE_RELAX_SEAM.get();
        } catch (IllegalStateException notReady) {
            return true;
        }
    }

    public static double couplerResidualTolerance() {
        try {
            return BRIDGE_COUPLER_TOLERANCE.get();
        } catch (IllegalStateException notReady) {
            return 0.05D;
        }
    }

    public static boolean bridgeSuppressesLift() {
        try {
            return BRIDGE_SUPPRESS_LIFT.get();
        } catch (IllegalStateException notReady) {
            return true;
        }
    }
}
