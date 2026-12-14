package com.tom.visturtle;

import java.util.UUID;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.joml.Quaternionf;

public record SyncTurtleCameraPacket(UUID cameraId, Quaternionf localRot, int zoom, boolean locked,
                                     ItemStack lens, boolean remove) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<SyncTurtleCameraPacket> TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath(VistaTurtleMod.MODID, "sync_turtle_camera"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SyncTurtleCameraPacket> STREAM_CODEC = StreamCodec.of(

            (buf, packet) -> {
                buf.writeUUID(packet.cameraId);
                buf.writeFloat(packet.localRot.x);
                buf.writeFloat(packet.localRot.y);
                buf.writeFloat(packet.localRot.z);
                buf.writeFloat(packet.localRot.w);
                buf.writeVarInt(packet.zoom);
                buf.writeBoolean(packet.locked);
                buf.writeBoolean(packet.remove);
                ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, packet.lens);
            },
            buf -> {
                UUID cameraId = buf.readUUID();
                Quaternionf rot = new Quaternionf(buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat()).normalize();
                int zoom = buf.readVarInt();
                boolean locked = buf.readBoolean();
                boolean remove = buf.readBoolean();
                ItemStack lens = ItemStack.OPTIONAL_STREAM_CODEC.decode(buf);
                return new SyncTurtleCameraPacket(cameraId, rot, zoom, locked, lens, remove);
            });

    @Override
    public CustomPacketPayload.Type<SyncTurtleCameraPacket> type() {
        return TYPE;
    }

    public static void handle(SyncTurtleCameraPacket packet, IPayloadContext context) {
        if (context.flow() == PacketFlow.CLIENTBOUND) {
            context.enqueueWork(() -> {
                if (CameraManager.clientPacketHandler != null) {
                    CameraManager.clientPacketHandler.accept(packet);
                }
            });
        } else if (context.player() instanceof ServerPlayer player) {
            context.enqueueWork(() -> CameraManager.serverApplyLookPacket(player, packet));
        }
    }
}
