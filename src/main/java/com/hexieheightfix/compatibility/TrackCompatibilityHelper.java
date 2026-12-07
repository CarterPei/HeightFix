package com.hexieheightfix.compatibility;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public final class TrackCompatibilityHelper {

    public static final String HEXIE_NAMESPACE = "hexie";

    public static final String CREATE_NAMESPACE = "create";

    private TrackCompatibilityHelper() {
    }

    public static boolean isHexie(BlockState state) {
        return classify(state) == TrackType.HEXIE;
    }

    public static TrackType classify(BlockState state) {
        if (state == null) {
            return TrackType.UNKNOWN;
        }
        return classify(state.getBlock());
    }

    public static TrackType classify(Block block) {
        if (block == null) {
            return TrackType.UNKNOWN;
        }
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
        if (id == null) {
            return TrackType.UNKNOWN;
        }
        String ns = id.getNamespace();
        return switch (ns) {
            case HEXIE_NAMESPACE -> TrackType.HEXIE;
            case CREATE_NAMESPACE -> TrackType.CREATE;
            default -> TrackType.UNKNOWN;
        };
    }
}
