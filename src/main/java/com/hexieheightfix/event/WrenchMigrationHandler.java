package com.hexieheightfix.event;

import com.hexieheightfix.HexieHeightFix;
import com.hexieheightfix.compatibility.TrackCompatibilityHelper;
import com.hexieheightfix.config.TrackHeightConfig;
import com.hexieheightfix.train.TrainLocator;
import com.hexieheightfix.train.TrainMigrationHandler;
import com.hexieheightfix.train.TrainMigrationResult;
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
 * 扳手列车迁移入口：<b>潜行 + 用 Create 扳手右键 Hexie 轨道</b>。
 *
 * <p><b>为什么要单独做一个入口：</b>Create 原生的扳手迁移是「两步式」——
 * 先右键车厢选中列车（{@code TrainRelocator.carriageWrenched} 把列车 id 记进
 * {@code relocatingTrain}），再右键目标轨道（{@code TrainRelocator.onClicked} 发出
 * {@code TrainRelocationPacket}）。而 {@code onClicked} 的字节码里有一条
 * {@code if (player.isShiftKeyDown()) { relocatingTrain = null; 提示 relocate.abort; return; }}
 * —— <b>潜行在原版里是「取消选中」</b>。</p>
 *
 * <p>因此本模组复用这个「未被占用的」组合：<b>潜行 + 右键</b>。
 * 触发条件严格排除了原版正在进行的迁移（{@link TrainRelocator#isRelocating()}），
 * 两边不会互相覆盖：</p>
 * <ul>
 *   <li>原版迁移进行中（已右键过车厢）→ 本模组直接放行，交给原版（含弯道支持）；</li>
 *   <li>未在迁移中 + 潜行 → 原版 {@code onClicked} 在第一步就 return，由本模组接管。</li>
 * </ul>
 *
 * <p>非潜行的普通扳手右键<b>完全不干预</b>（v1.0.1-alpha 的旧实现会在这里刷
 * 「未找到可迁移的列车」红字，已修掉）。</p>
 */
@EventBusSubscriber(modid = HexieHeightFix.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public final class WrenchMigrationHandler {

    private WrenchMigrationHandler() {
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!TrackHeightConfig.wrenchMigrationEnabled()) {
            return;
        }
        // 只在服务端判定：迁移会改逻辑侧数据，客户端不参与
        Level level = event.getLevel();
        if (level.isClientSide()) {
            return;
        }
        // 只认主手，避免双手各持扳手时触发两次
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        if (!(event.getItemStack().getItem() instanceof WrenchItem)) {
            return;
        }
        Player player = event.getEntity();
        // 潜行是本模组的触发条件；原版在潜行时是「取消选中」，不会冲突
        if (!player.isShiftKeyDown()) {
            return;
        }
        // 原版两步式迁移进行中 → 不插手（原版还带弯道信息，比我们准）
        if (TrainRelocator.isRelocating()) {
            return;
        }

        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        if (!TrackCompatibilityHelper.isHexie(state)) {
            return;
        }

        double radius = TrackHeightConfig.migrationRadius();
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
