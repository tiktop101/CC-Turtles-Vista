package com.tom.visturtle;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import com.mojang.logging.LogUtils;
import dan200.computercraft.api.turtle.ITurtleAccess;
import dan200.computercraft.api.turtle.TurtleSide;
import dan200.computercraft.shared.turtle.blocks.TurtleBlockEntity;
import net.minecraft.server.MinecraftServer;
import net.mehvahdjukaar.vista.VistaMod;
import net.mehvahdjukaar.vista.common.broadcast.BroadcastManager;
import net.mehvahdjukaar.vista.common.view_finder.ViewFinderBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.slf4j.Logger;

public final class CameraManager {
    private static final Logger LOGGER = LogUtils.getLogger();

    public record Mount(ResourceKey<Level> dimension, BlockPos pos, Direction direction) {
    }

    private static final Map<UUID, ViewFinderBlockEntity> SERVER_CAMS = new HashMap<>();
    private static final Map<UUID, ViewFinderBlockEntity> CLIENT_CAMS = new HashMap<>();
    private static final Map<UUID, Mount> SERVER_MOUNTS = new HashMap<>();
    private static final Map<UUID, Mount> CLIENT_MOUNTS = new HashMap<>();

    public static volatile java.util.function.Supplier<Level> clientLevelSupplier;
    public static volatile java.util.function.Consumer<SyncTurtleCameraPacket> clientPacketHandler;

    public static Level clientLevel() {
        return clientLevelSupplier != null ? clientLevelSupplier.get() : null;
    }

    private static final Field UUID_FIELD = initUuidField();

    private static Field initUuidField() {
        try {
            Field f = ViewFinderBlockEntity.class.getDeclaredField("myUUID");
            f.setAccessible(true);
            return f;
        } catch (ReflectiveOperationException e) {
            LOGGER.error("Could not access ViewFinderBlockEntity.myUUID; turtle cameras will not work", e);
            return null;
        }
    }

    private CameraManager() {
    }

    public static Mount mount(UUID cameraId, boolean clientSide) {
        return (clientSide ? CLIENT_MOUNTS : SERVER_MOUNTS).get(cameraId);
    }

    public static void pruneOrphans(MinecraftServer server) {
        if (SERVER_MOUNTS.isEmpty()) {
            return;
        }
        List<UUID> dead = new ArrayList<>();
        for (Map.Entry<UUID, Mount> entry : SERVER_MOUNTS.entrySet()) {
            Mount mount = entry.getValue();
            ServerLevel level = server.getLevel(mount.dimension());
            if (level == null || !turtleStillMounted(level, mount.pos(), entry.getKey())) {
                dead.add(entry.getKey());
            }
        }
        for (UUID id : dead) {
            Mount mount = SERVER_MOUNTS.get(id);
            detach(mount == null ? null : server.getLevel(mount.dimension()), id);
        }
    }

    private static boolean turtleStillMounted(ServerLevel level, BlockPos pos, UUID cameraId) {
        if (!level.isLoaded(pos)) {
            return true;
        }
        if (!(level.getBlockEntity(pos) instanceof TurtleBlockEntity turtleBe)) {
            return false;
        }
        ITurtleAccess turtle = turtleBe.getAccess();
        if (turtle == null) {
            return false;
        }
        for (TurtleSide side : TurtleSide.values()) {
            if (cameraId.equals(cameraId(turtle, side, false))) {
                return true;
            }
        }
        return false;
    }

    public static void detach(@Nullable ServerLevel level, UUID id) {
        SERVER_MOUNTS.remove(id);
        SERVER_HEADINGS.remove(id);
        SERVER_CAMS.remove(id);
        if (level != null) {
            BroadcastManager.getInstance(level).unlinkFeed(id);
            PacketDistributor.sendToAllPlayers(
                    new SyncTurtleCameraPacket(id, new Quaternionf(), 1, false, ItemStack.EMPTY, true));
        }
    }

    private static final class Heading {
        float prev;
        float curr;
        BlockPos lastPos;
        ResourceKey<Level> lastDim;
    }

    private static final Map<UUID, Heading> SERVER_HEADINGS = new HashMap<>();
    private static final Map<UUID, Heading> CLIENT_HEADINGS = new HashMap<>();

    private static void stepHeading(Map<UUID, Heading> map, UUID id, Mount mount) {
        float target = mount.direction().toYRot();
        Heading h = map.get(id);
        if (h == null) {
            h = new Heading();
            h.prev = target;
            h.curr = target;
            h.lastPos = mount.pos();
            h.lastDim = mount.dimension();
            map.put(id, h);
            return;
        }
        boolean teleport = !mount.dimension().equals(h.lastDim)
                || h.lastPos == null || h.lastPos.distManhattan(mount.pos()) > 4;
        if (teleport) {
            h.prev = target;
            h.curr = target;
        } else {
            h.prev = h.curr;
            float delta = net.minecraft.util.Mth.wrapDegrees(target - h.curr);
            h.curr = net.minecraft.util.Mth.wrapDegrees(h.curr + delta * 0.4F);
        }
        h.lastPos = mount.pos();
        h.lastDim = mount.dimension();
    }

    public static float smoothedYaw(UUID cameraId, boolean clientSide, float partialTicks) {
        Heading h = (clientSide ? CLIENT_HEADINGS : SERVER_HEADINGS).get(cameraId);
        if (h == null) {
            Mount mount = mount(cameraId, clientSide);
            return mount != null ? mount.direction().toYRot() : 0.0F;
        }
        return net.minecraft.util.Mth.rotLerp(partialTicks, h.prev, h.curr);
    }

    public static UUID cameraId(ITurtleAccess turtle, TurtleSide side, boolean generate) {
        DataComponentPatch patch = turtle.getUpgradeData(side);

        java.util.Optional<? extends UUID> opt = patch.get(VistaTurtleMod.CAMERA_ID.get());
        UUID id = opt == null ? null : opt.orElse(null);
        if (id == null && generate) {
            id = UUID.randomUUID();
            turtle.setUpgradeData(side,
                    DataComponentPatch.builder().set(VistaTurtleMod.CAMERA_ID.get(), id).build());
        }
        return id;
    }

    private static void setUuid(ViewFinderBlockEntity vf, UUID id) {
        if (UUID_FIELD == null) {
            return;
        }
        try {
            UUID_FIELD.set(vf, id);
        } catch (ReflectiveOperationException e) {
            LOGGER.error("Failed to set viewfinder UUID", e);
        }
    }

    public static void update(ITurtleAccess turtle, TurtleSide side) {
        Level level = turtle.getLevel();
        if (level == null) {
            return;
        }
        boolean clientSide = level.isClientSide();
        UUID id = cameraId(turtle, side, !clientSide);
        if (id == null) {
            return;
        }
        Mount mount = new Mount(level.dimension(), turtle.getPosition(), turtle.getDirection());
        if (clientSide) {
            CLIENT_MOUNTS.put(id, mount);
            stepHeading(CLIENT_HEADINGS, id, mount);
            ViewFinderBlockEntity vf = CLIENT_CAMS.get(id);
            if (vf != null) {

                ViewFinderBlockEntity.tick(level, mount.pos(), vf.getBlockState(), vf);
            }
        } else {
            SERVER_MOUNTS.put(id, mount);
            stepHeading(SERVER_HEADINGS, id, mount);
            ViewFinderBlockEntity vf = ensureServer(turtle, side, id, mount);
            if (vf != null) {
                ViewFinderBlockEntity.tick(level, mount.pos(), vf.getBlockState(), vf);
            }
            CameraData data = CameraData.get((ServerLevel) level);
            if (data != null) {
                CameraData.State state = data.states.get(id);
                if (state != null && (!mount.pos().equals(state.lastPos)
                        || !mount.dimension().equals(state.dimensionKey))) {
                    state.lastPos = mount.pos();
                    state.dimensionKey = mount.dimension();
                    data.setDirty();
                }
            }
        }
    }

    public static ViewFinderBlockEntity serverVf(ITurtleAccess turtle, TurtleSide side) {
        Level level = turtle.getLevel();
        if (!(level instanceof ServerLevel sl)) {
            return null;
        }
        UUID id = cameraId(turtle, side, true);
        Mount mount = new Mount(sl.dimension(), turtle.getPosition(), turtle.getDirection());
        SERVER_MOUNTS.put(id, mount);
        return ensureServer(turtle, side, id, mount);
    }

    public static UUID serverCameraId(ITurtleAccess turtle, TurtleSide side) {
        return cameraId(turtle, side, true);
    }

    public static ViewFinderBlockEntity serverVfById(UUID cameraId) {
        return SERVER_CAMS.get(cameraId);
    }

    private static ViewFinderBlockEntity ensureServer(ITurtleAccess turtle, TurtleSide side, UUID id, Mount mount) {
        if (!(turtle.getLevel() instanceof ServerLevel sl)) {
            return null;
        }
        ViewFinderBlockEntity vf = SERVER_CAMS.get(id);
        boolean created = false;
        if (vf == null) {
            vf = new ViewFinderBlockEntity(mount.pos(), VistaMod.VIEWFINDER.get().defaultBlockState());
            setUuid(vf, id);

            vf.setLevel(sl);
            vf.setReferenceFrame(new TurtleReferenceFrame(id, false));
            CameraData data = CameraData.get(sl);
            if (data != null) {
                applyState(vf, data.getOrCreate(id, mount));
            }
            SERVER_CAMS.put(id, vf);
            created = true;
        }
        if (!(vf.getReferenceFrame() instanceof TurtleReferenceFrame)) {
            vf.setReferenceFrame(new TurtleReferenceFrame(id, false));
        }
        BroadcastManager broadcasts = BroadcastManager.getInstance(sl);
        if (!(broadcasts.getFeedLocationById(id) instanceof TurtleBroadcastLocation)) {
            broadcasts.linkFeed(id, new TurtleBroadcastLocation(mount.dimension(), id));
        }
        if (created) {
            vf.syncToClients();
        }
        return vf;
    }

    private static void applyState(ViewFinderBlockEntity vf, CameraData.State state) {
        vf.setZoomLevel(state.zoom);
        vf.setLocked(state.locked);
        vf.setLocalOrientation(net.mehvahdjukaar.moonlight.api.util.math.EntityAngles
                .of(state.pitch, state.yaw).toQuaternion());
        vf.snapToWantedRotationInstantly();
        if (!state.lens.isEmpty()) {
            vf.setDisplayedItem(state.lens.copy());
        }
    }

    public static void saveAim(ViewFinderBlockEntity vf, UUID id, ServerLevel level) {
        CameraData data = CameraData.get(level);
        if (data == null) {
            return;
        }
        CameraData.State state = data.states.get(id);
        if (state == null) {
            return;
        }
        var angles = net.mehvahdjukaar.moonlight.api.util.math.EntityAngles
                .fromQuaternion(vf.getLocalOrientation(1.0F));
        state.yaw = angles.yaw();
        state.pitch = angles.pitch();
        state.zoom = vf.getZoomLevel();
        state.locked = vf.isLocked();
        state.lens = vf.getDisplayedItem().copy();
        data.setDirty();
    }

    public static void serverUnequip(ITurtleAccess turtle, TurtleSide side) {
        UUID id = cameraId(turtle, side, false);
        if (id == null) {
            return;
        }
        ViewFinderBlockEntity vf = SERVER_CAMS.remove(id);
        Mount mount = SERVER_MOUNTS.remove(id);
        SERVER_HEADINGS.remove(id);
        Level level = turtle.getLevel();
        if (vf != null) {
            ItemStack lens = vf.getDisplayedItem();
            if (!lens.isEmpty() && level instanceof ServerLevel sl) {
                CameraData data = CameraData.get(sl);
                if (data != null && data.states.get(id) != null) {
                    data.states.get(id).lens = ItemStack.EMPTY;
                    data.setDirty();
                }
                giveOrDrop(turtle, lens.copy());
            }
        }
        if (level instanceof ServerLevel sl) {
            BroadcastManager.getInstance(sl).unlinkFeed(id);
            BlockPos pos = mount != null ? mount.pos() : turtle.getPosition();
            PacketDistributor.sendToPlayersNear(sl, null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 96.0,
                    new SyncTurtleCameraPacket(id, new Quaternionf(), 1, false, ItemStack.EMPTY, true));
        }
    }

    private static void giveOrDrop(ITurtleAccess turtle, ItemStack stack) {
        Container inventory = turtle.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            if (inventory.getItem(i).isEmpty()) {
                inventory.setItem(i, stack);
                return;
            }
        }
        Level level = turtle.getLevel();
        BlockPos pos = turtle.getPosition();
        level.addFreshEntity(new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, stack));
    }

    public static void broadcastState(ServerLevel level, UUID cameraId, Quaternionf localRot, int zoom, boolean locked) {
        Mount mount = SERVER_MOUNTS.get(cameraId);
        if (mount == null) {
            return;
        }
        ViewFinderBlockEntity vf = SERVER_CAMS.get(cameraId);
        ItemStack lens = vf != null ? vf.getDisplayedItem().copy() : ItemStack.EMPTY;
        PacketDistributor.sendToPlayersNear(level, null,
                mount.pos().getX() + 0.5, mount.pos().getY() + 0.5, mount.pos().getZ() + 0.5, 96.0,
                new SyncTurtleCameraPacket(cameraId, localRot, zoom, locked, lens, false));
    }

    public static void serverApplyLookPacket(net.minecraft.server.level.ServerPlayer player, SyncTurtleCameraPacket packet) {
        ViewFinderBlockEntity vf = SERVER_CAMS.get(packet.cameraId());
        if (vf == null) {
            return;
        }
        Mount mount = SERVER_MOUNTS.get(packet.cameraId());
        if (mount == null) {
            return;
        }
        boolean near = player.level().dimension() == mount.dimension()
                && player.blockPosition().closerThan(mount.pos(), 32);
        UUID currentUser = vf.getCurrentUser();
        if (currentUser != null && !currentUser.equals(player.getUUID())) {
            return;
        }
        if (currentUser == null && !near) {
            return;
        }
        vf.setTrustedInternalAttributes(packet.localRot(), packet.zoom(), packet.locked());
        if (packet.remove()) {
            vf.setCurrentUser(null);
        } else {
            vf.setCurrentUser(player.getUUID());
        }
        saveAim(vf, packet.cameraId(), player.serverLevel());
        vf.syncToClients();
    }

    public static ViewFinderBlockEntity clientGetOrCreate(UUID cameraId, Level level) {
        ViewFinderBlockEntity vf = CLIENT_CAMS.get(cameraId);
        if (vf != null) {
            if (vf.getLevel() != level) {
                vf.setLevel(level);
                vf.setReferenceFrame(new TurtleReferenceFrame(cameraId, true));
            }
            return vf;
        }
        Mount mount = CLIENT_MOUNTS.get(cameraId);
        BlockPos pos = mount != null ? mount.pos() : BlockPos.ZERO;
        vf = new ViewFinderBlockEntity(pos, VistaMod.VIEWFINDER.get().defaultBlockState());
        setUuid(vf, cameraId);
        vf.setLevel(level);
        vf.setReferenceFrame(new TurtleReferenceFrame(cameraId, true));
        CLIENT_CAMS.put(cameraId, vf);
        return vf;
    }

    public static void clientRemove(UUID cameraId) {
        CLIENT_CAMS.remove(cameraId);
        CLIENT_MOUNTS.remove(cameraId);
        CLIENT_HEADINGS.remove(cameraId);
    }

    public static class CameraData extends SavedData {
        public static class State {
            public float yaw = 0.0F;
            public float pitch = 0.0F;
            public int zoom = 1;
            public boolean locked = false;
            public ItemStack lens = ItemStack.EMPTY;
            public ResourceKey<Level> dimensionKey = Level.OVERWORLD;
            public BlockPos lastPos = BlockPos.ZERO;
        }

        public final Map<UUID, State> states = new HashMap<>();

        public static CameraData get(ServerLevel level) {
            if (level.getServer() == null || level.getServer().overworld() == null) {
                return null;
            }
            return level.getServer().overworld().getDataStorage().computeIfAbsent(
                    new SavedData.Factory<>(CameraData::new, CameraData::load), "ccturtlesvista_cameras");
        }

        public State getOrCreate(UUID id, Mount mount) {
            State state = states.get(id);
            if (state == null) {
                state = new State();
                state.dimensionKey = mount.dimension();
                state.lastPos = mount.pos();
                states.put(id, state);
                setDirty();
            }
            return state;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            for (Map.Entry<UUID, State> entry : states.entrySet()) {
                State s = entry.getValue();
                CompoundTag c = new CompoundTag();
                c.putFloat("yaw", s.yaw);
                c.putFloat("pitch", s.pitch);
                c.putInt("zoom", s.zoom);
                c.putBoolean("locked", s.locked);
                if (!s.lens.isEmpty()) {
                    c.put("lens", s.lens.save(registries));
                }
                c.putString("dim", s.dimensionKey.location().toString());
                c.putLong("pos", s.lastPos.asLong());
                tag.put(entry.getKey().toString(), c);
            }
            return tag;
        }

        public static CameraData load(CompoundTag tag, HolderLookup.Provider registries) {
            CameraData data = new CameraData();
            for (String key : tag.getAllKeys()) {
                UUID id;
                try {
                    id = UUID.fromString(key);
                } catch (IllegalArgumentException e) {
                    continue;
                }
                CompoundTag c = tag.getCompound(key);
                State s = new State();
                s.yaw = c.getFloat("yaw");
                s.pitch = c.getFloat("pitch");
                s.zoom = c.getInt("zoom");
                s.locked = c.getBoolean("locked");
                if (c.contains("lens")) {
                    s.lens = ItemStack.parseOptional(registries, c.getCompound("lens"));
                }
                s.dimensionKey = ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
                        net.minecraft.resources.ResourceLocation.parse(c.getString("dim")));
                s.lastPos = BlockPos.of(c.getLong("pos"));
                data.states.put(id, s);
            }
            return data;
        }
    }
}
