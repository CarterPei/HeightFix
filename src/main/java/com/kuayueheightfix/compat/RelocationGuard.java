package com.kuayueheightfix.compat;

import com.kuayueheightfix.config.KuayueHeightConfig;
import com.mojang.logging.LogUtils;
import com.simibubi.create.Create;
import com.simibubi.create.content.trains.entity.Train;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;

import java.util.UUID;

/**
 * 扳手迁移的前置拦截。
 *
 * <p>Hexie 自研车辆（{@code willow.train.hexie...AssembledVehicleMotion}）的位置由它自己的
 * {@code CreateRouteBinding} 驱动，而不是 Create 的列车点。Create 的
 * {@code TrainRelocator.relocate} 只改 Create 侧数据，Hexie 车辆层随后会以
 * 「Selected track edge changed; route must be rebound」持续失败（该日志按内容去重，只出现一次），
 * 实体停在原地。表现为「提示迁移成功，但车没动」。</p>
 *
 * <p>因此这里在 Create 处理迁移包之前拦截：Hexie 车辆迁往非 Hexie 轨道时直接取消并说明原因，
 * 而不是让 Create 报一个假的成功。</p>
 */
public final class RelocationGuard {

    private static final Logger LOGGER = LogUtils.getLogger();

    private static final String HEXIE_NAMESPACE = "hexie";
    private static final String HEXIE_PACKAGE = "willow.train.hexie.";

    private RelocationGuard() {
    }

    /** @return true 表示已拦截（调用方必须 cancel） */
    public static boolean blockUnsupportedRelocation(ServerPlayer player, UUID trainId, BlockPos pos) {
        if (player == null || trainId == null || pos == null) {
            return false;
        }
        if (!KuayueHeightConfig.blockHexieVehicleRelocation()) {
            return false;
        }

        Level level = player.level();
        Train train = findTrain(trainId);
        if (train == null || !isHexieVehicle(train)) {
            return false;
        }

        String namespace = blockNamespace(level.getBlockState(pos));
        if (HEXIE_NAMESPACE.equals(namespace)) {
            return false;
        }

        LOGGER.info("[HeightFix/Reverse/Guard] 已拦截 Hexie 车辆迁移：列车={}（{}），目标方块={}（命名空间={}）。"
                        + "Hexie 车辆层只重绑 Hexie 轨道路线，迁到其它轨道会让实体停在原地。",
                trainId, train.getClass().getSimpleName(), pos.toShortString(),
                namespace == null ? "未知" : namespace);

        player.displayClientMessage(Component
                .literal("该列车是 Hexie 自研车辆，其运动层只接受 Hexie 轨道；"
                        + "迁到这条轨道会让车辆实体卡在原地，已取消迁移。")
                .withStyle(ChatFormatting.RED), false);
        return true;
    }

    private static Train findTrain(UUID trainId) {
        try {
            if (Create.RAILWAYS != null && Create.RAILWAYS.trains != null) {
                return Create.RAILWAYS.trains.get(trainId);
            }
        } catch (Throwable failed) {
            LOGGER.debug("[HeightFix/Reverse/Guard] 读取列车表失败，跳过拦截。", failed);
        }
        return null;
    }

    private static boolean isHexieVehicle(Train train) {
        for (Class<?> type = train.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            if (type.getName().startsWith(HEXIE_PACKAGE)) {
                return true;
            }
        }
        return false;
    }

    private static String blockNamespace(BlockState state) {
        if (state == null || state.isAir()) {
            return null;
        }
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return id == null ? null : id.getNamespace();
    }
}
