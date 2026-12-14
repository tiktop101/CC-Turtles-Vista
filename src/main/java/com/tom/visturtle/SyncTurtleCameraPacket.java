package com.tom.visturtle;

import java.util.UUID;
import net.mehvahdjukaar.moonlight.api.platform.network.ChannelHandler;
import net.mehvahdjukaar.moonlight.api.platform.network.Message;
import net.mehvahdjukaar.moonlight.api.platform.network.NetworkDir;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

public record SyncTurtleCameraPacket(UUID cameraId, float localYaw, float pitch, int zoom, boolean locked,
                                     boolean remove, ItemStack lens) implements Message {

    public SyncTurtleCameraPacket(FriendlyByteBuf buf) {
        this(buf.readUUID(), buf.readFloat(), buf.readFloat(), buf.readVarInt(), buf.readBoolean(),
                buf.readBoolean(), buf.readItem());
    }

    @Override
    public void writeToBuffer(FriendlyByteBuf buf) {
        buf.writeUUID(cameraId);
        buf.writeFloat(localYaw);
        buf.writeFloat(pitch);
        buf.writeVarInt(zoom);
        buf.writeBoolean(locked);
        buf.writeBoolean(remove);
        buf.writeItem(lens);
    }

    @Override
    public void handle(ChannelHandler.Context context) {
        if (context.getDirection() == NetworkDir.PLAY_TO_CLIENT) {
            if (CameraManager.clientPacketHandler != null) {
                CameraManager.clientPacketHandler.accept(this);
            }
        } else if (context.getSender() instanceof ServerPlayer player) {
            CameraManager.serverApplyLookPacket(player, this);
        }
    }
}
