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

@EventBusSubscriber(modid = HexieHeightFix.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public final class WrenchMigrationHandler {

    private WrenchMigrationHandler() {
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!TrackHeightConfig.wrenchMigrationEnabled()) {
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
