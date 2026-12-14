package com.tom.visturtle;

import net.mehvahdjukaar.moonlight.api.misc.TileOrEntityTarget;
import net.mehvahdjukaar.moonlight.api.util.math.EntityAngles;
import net.mehvahdjukaar.vista.common.view_finder.ReferenceFrame;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;

public class TurtleReferenceFrame implements ReferenceFrame {
    private final java.util.UUID cameraId;
    private final boolean clientSide;

    public TurtleReferenceFrame(java.util.UUID cameraId, boolean clientSide) {
        this.cameraId = cameraId;
        this.clientSide = clientSide;
    }

    @Override
    public Vec3 position(float partialTicks) {
        CameraManager.Mount mount = CameraManager.mount(cameraId, clientSide);
        if (mount == null) {
            return Vec3.ZERO;
        }
        BlockPos pos = mount.pos();

        return new Vec3(pos.getX() + 0.5, pos.getY() + 0.85, pos.getZ() + 0.5);
    }

    @Override
    public Quaternionf getRotation(float partialTicks) {
        if (CameraManager.mount(cameraId, clientSide) == null) {
            return new Quaternionf();
        }

        return EntityAngles.of(0.0F, CameraManager.smoothedYaw(cameraId, clientSide, partialTicks)).toQuaternion();
    }

    @Override
    public Vec3 velocity() {
        return Vec3.ZERO;
    }

    @Override
    public @Nullable TileOrEntityTarget makeNetworkTarget() {

        return null;
    }

    @Override
    public boolean isStillValid(Player player) {
        return CameraManager.mount(cameraId, clientSide) != null;
    }

    @Override
    public void syncToServer(Quaternionf localRot, int zoom, boolean locked, boolean removeOwner, Player player) {
        PacketDistributor.sendToServer(
                new SyncTurtleCameraPacket(cameraId, localRot, zoom, locked, ItemStack.EMPTY, removeOwner));
    }

    @Override
    public void syncToCLients(ServerLevel level, Quaternionf localRot, int zoom, boolean locked) {
        CameraManager.broadcastState(level, cameraId, localRot, zoom, locked);
    }
}
