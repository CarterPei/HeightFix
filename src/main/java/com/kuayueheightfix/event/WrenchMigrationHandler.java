package com.kuayueheightfix.event;

import com.hexieheightfix.HexieHeightFix;
import com.kuayueheightfix.compat.KuayueTrackTypes;
import com.kuayueheightfix.config.KuayueHeightConfig;
import com.kuayueheightfix.train.TrainLocator;
import com.kuayueheightfix.train.TrainMigrationHandler;
import com.kuayueheightfix.train.TrainMigrationResult;
import com.simibubi.create.content.equipment.wrench.WrenchItem;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.entity.TrainRelocator;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * 扳手列车迁移入口：<b>潜行 + 用 Create 扳手右键 Kuayue 轨道</b>。
 *
 * <p><b>为什么不直接复用原版交互：</b>Create 原生扳手迁移是两步式，
 * 先右键车厢选中（{@code carriageWrenched} 写入 {@code relocatingTrain}），
 * 再右键目标轨道（{@code onClicked} 发 {@code TrainRelocationPacket}）。
 * 而 {@code onClicked} 字节码里有一条
 * {@code if (player.isShiftKeyDown()) { relocatingTrain = null; 提示 relocate.abort; return; }}
 * —— 原版里<b>潜行是「取消选中」</b>，正好是一块没被占用的组合。</p>
 *
 * <p>冲突处理：{@link TrainRelocator#isRelocating()} 为真时直接放行给原版
 * （原版还带弯道信息，比我们准）；为假且玩家潜行时才由本模组接管。
 * 非潜行的普通扳手右键完全不干预。</p>
 */
@EventBusSubscriber(modid = HexieHeightFix.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public final class WrenchMigrationHandler {

    private WrenchMigrationHandler() {
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!KuayueHeightConfig.wrenchMigrationEnabled()) {
            return;
        }
        Level level = event.getLevel();
        if (level.isClientSide()) {
            return;
        }
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        if (!(event.getItemStack().getItem() instanceof WrenchItem)) {
            return;
        }
        Player player = event.getEntity();
        if (!player.isShiftKeyDown()) {
            return;
        }
        if (TrainRelocator.isRelocating()) {
            return;
        }

        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        if (!KuayueTrackTypes.isTargetTrack(state)) {
            return;
        }

        double radius = KuayueHeightConfig.migrationRadius();
        Train train = TrainLocator.findCandidate(level, player, radius);
        if (train == null) {
            player.displayClientMessage(Component
                    .literal(String.format("附近 %.0f 格内没有可迁移的列车。", radius))
                    .withStyle(ChatFormatting.RED), false);
            return;
        }

        BlockHitResult hit = event.getHitVec();
        Vec3 hitLocation = hit == null ? Vec3.atCenterOf(pos) : hit.getLocation();

        TrainMigrationResult result = TrainMigrationHandler.migrate(level, pos, hitLocation, player, train);

        player.displayClientMessage(Component.literal(result.message())
                .withStyle(result.success() ? ChatFormatting.GREEN : ChatFormatting.RED), false);
        if (result.success()) {
            event.setCanceled(true);
        }
    }
}
