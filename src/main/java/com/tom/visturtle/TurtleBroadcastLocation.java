package com.tom.visturtle;

import java.util.UUID;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.mehvahdjukaar.vista.common.broadcast.BroadcastLocationType;
import net.mehvahdjukaar.vista.common.broadcast.IBroadcastLocation;
import net.mehvahdjukaar.vista.common.broadcast.TriResult;
import net.mehvahdjukaar.vista.common.cassette.IBroadcastSource;
import net.mehvahdjukaar.vista.common.view_finder.ViewFinderBlockEntity;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import io.netty.buffer.ByteBuf;

public record TurtleBroadcastLocation(ResourceKey<Level> dimension, UUID cameraId) implements IBroadcastLocation {

    private static final Codec<ResourceKey<Level>> DIMENSION_CODEC = ResourceLocation.CODEC
            .xmap(rl -> ResourceKey.create(Registries.DIMENSION, rl), ResourceKey::location);
    private static final StreamCodec<ByteBuf, ResourceKey<Level>> DIMENSION_STREAM_CODEC = ResourceLocation.STREAM_CODEC
            .map(rl -> ResourceKey.create(Registries.DIMENSION, rl), ResourceKey::location);

    public static final BroadcastLocationType TYPE = new BroadcastLocationType(
            RecordCodecBuilder.<TurtleBroadcastLocation>mapCodec(
                    instance -> instance.group(
                                    DIMENSION_CODEC.fieldOf("dimension").forGetter(TurtleBroadcastLocation::dimension),
                                    UUIDUtil.CODEC.fieldOf("camera").forGetter(TurtleBroadcastLocation::cameraId))
                            .apply(instance, TurtleBroadcastLocation::new)),
            StreamCodec.composite(
                    DIMENSION_STREAM_CODEC, TurtleBroadcastLocation::dimension,
                    UUIDUtil.STREAM_CODEC, TurtleBroadcastLocation::cameraId,
                    TurtleBroadcastLocation::new));

    @Override
    public TriResult<IBroadcastSource> get(boolean isClient) {
        if (isClient) {
            Level level = CameraManager.clientLevel();
            if (level == null || level.dimension() != dimension) {
                return TriResult.empty();
            }
            if (CameraManager.mount(cameraId, true) == null) {
                return TriResult.empty();
            }
            ViewFinderBlockEntity vf = CameraManager.clientGetOrCreate(cameraId, level);
            return TriResult.valid(vf);
        }
        ViewFinderBlockEntity vf = CameraManager.serverVfById(cameraId);
        return vf != null ? TriResult.valid(vf) : TriResult.empty();
    }

    @Override
    public BroadcastLocationType type() {
        return TYPE;
    }

    @Nullable
    @Override
    public GlobalPos getChunkSendPosition() {

        CameraManager.Mount mount = CameraManager.mount(cameraId, false);
        return mount != null ? GlobalPos.of(mount.dimension(), mount.pos()) : null;
    }

    @Override
    public MutableComponent getTooltipComponent(Level level) {
        return Component.translatable("tooltip.ccturtlesvista.turtle_camera");
    }
}
