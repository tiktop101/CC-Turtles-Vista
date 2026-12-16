package com.tom.visturtle;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;
import dan200.computercraft.shared.turtle.blocks.TurtleBlockEntity;
import net.mehvahdjukaar.vista.VistaMod;
import net.mehvahdjukaar.vista.common.BroadcastManager;
import net.mehvahdjukaar.vista.common.view_finder.ViewFinderBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import dan200.computercraft.api.turtle.ITurtleAccess;
import dan200.computercraft.api.turtle.TurtleSide;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.Nullable;

public final class CameraManager {
    private static final Logger LOGGER = LogManager.getLogger("ccturtlesvista");

    public record Mount(ResourceKey<Level> dimension, BlockPos pos, float yawDegrees) {
    }

    public static class State {
        public float localYaw = 0.0F;
        public float pitch = 0.0F;
        public int zoom = 1;
        public boolean locked = false;
        public ItemStack lens = ItemStack.EMPTY;
        public ResourceKey<Level> dimensionKey = Level.OVERWORLD;
        public BlockPos lastPos = BlockPos.ZERO;
    }

    private static final Map<UUID, ViewFinderBlockEntity> SERVER_CAMS = new HashMap<>();
    private static final Map<UUID, ViewFinderBlockEntity> CLIENT_CAMS = new HashMap<>();
    private static final Map<UUID, Mount> SERVER_MOUNTS = new HashMap<>();
    private static final Map<UUID, Mount> CLIENT_MOUNTS = new HashMap<>();
    private static final Map<UUID, State> CLIENT_STATES = new HashMap<>();

    public static volatile Supplier<Level> clientLevelSupplier;
    public static volatile Consumer<SyncTurtleCameraPacket> clientPacketHandler;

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

    public static Level clientLevel() {
        return clientLevelSupplier != null ? clientLevelSupplier.get() : null;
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
            VistaTurtleMod.CHANNEL.sendToAllClientPlayers(new SyncTurtleCameraPacket(
                    id, 0.0F, 0.0F, 1, false, true, ItemStack.EMPTY));
        }
    }

    public static float norm180(float deg) {
        float d = deg % 360.0F;
        if (d <= -180.0F) {
            d += 360.0F;
        } else if (d > 180.0F) {
            d -= 360.0F;
        }
        return d;
    }

    public static UUID cameraId(ITurtleAccess turtle, TurtleSide side, boolean generate) {
        CompoundTag tag = turtle.getUpgradeNBTData(side);
        if (tag == null) {
            return null;
        }
        UUID id = VistaCameraUpgrade.uuidFromTag(tag);
        if (id == null && generate) {
            id = UUID.randomUUID();
            tag.putUUID(VistaTurtleMod.NBT_KEY, id);
            turtle.updateUpgradeNBTData(side);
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
        Mount mount = new Mount(level.dimension(), turtle.getPosition(), turtle.getDirection().toYRot());
        if (clientSide) {
            clientTickCamera(id, mount);
        } else {
            serverTickCamera(id, mount, (ServerLevel) level);
        }
    }

    private static final class Heading {
        float curr;
        BlockPos lastPos;
        ResourceKey<Level> lastDim;
    }

    private static final Map<UUID, Heading> SERVER_HEADINGS = new HashMap<>();
    private static final Map<UUID, Heading> CLIENT_HEADINGS = new HashMap<>();

    private static float stepHeading(Map<UUID, Heading> map, UUID id, Mount mount) {
        float target = mount.yawDegrees();
        Heading h = map.get(id);
        if (h == null) {
            h = new Heading();
            h.curr = target;
            h.lastPos = mount.pos();
            h.lastDim = mount.dimension();
            map.put(id, h);
            return h.curr;
        }
        boolean teleport = !mount.dimension().equals(h.lastDim)
                || h.lastPos == null || h.lastPos.distManhattan(mount.pos()) > 4;
        h.curr = teleport ? target : norm180(h.curr + norm180(target - h.curr) * 0.4F);
        h.lastPos = mount.pos();
        h.lastDim = mount.dimension();
        return h.curr;
    }

    private static float headingCurrent(Map<UUID, Heading> map, UUID id, Mount mount) {
        Heading h = map.get(id);
        return h != null ? h.curr : mount.yawDegrees();
    }

    private static void applyRender(ViewFinderBlockEntity vf, State state, Mount mount, float headingYaw) {
        if (vf instanceof TurtleViewFinder turtleVf) {
            turtleVf.setTurtlePos(mount.pos());
        }
        float globalYaw = norm180(headingYaw + state.localYaw);

        ViewFinderBlockEntity.tick(vf.getLevel(), mount.pos(), vf.getBlockState(), vf);
        vf.setYaw(vf.selfAccess, globalYaw);
        vf.setPitch(vf.selfAccess, state.pitch);
    }

    public static ViewFinderBlockEntity serverTickCamera(UUID id, Mount mount, ServerLevel sl) {
        SERVER_MOUNTS.put(id, mount);
        float heading = stepHeading(SERVER_HEADINGS, id, mount);
        ViewFinderBlockEntity vf = ensureServerCamera(id, mount, sl);
        CameraData data = CameraData.get(sl);
        if (vf != null && data != null) {
            State state = data.getOrCreate(id, mount);
            applyRender(vf, state, mount, heading);

            if (state.lastPos == null
                    || !SectionPos.of(state.lastPos).equals(SectionPos.of(mount.pos()))
                    || !mount.dimension().equals(state.dimensionKey)) {
                BroadcastManager.getInstance(sl).linkFeed(id, GlobalPos.of(mount.dimension(), mount.pos()));
                state.lastPos = mount.pos();
                state.dimensionKey = mount.dimension();
                data.setDirty();
            }
        }
        return vf;
    }

    public static void clientTickCamera(UUID id, Mount mount) {
        CLIENT_MOUNTS.put(id, mount);
        float heading = stepHeading(CLIENT_HEADINGS, id, mount);
        ViewFinderBlockEntity vf = CLIENT_CAMS.get(id);
        State state = CLIENT_STATES.get(id);
        if (vf != null && state != null) {
            applyRender(vf, state, mount, heading);
        }
    }

    public static State serverStateById(UUID id, Mount mount, ServerLevel sl) {
        ensureServerCamera(id, mount, sl);
        CameraData data = CameraData.get(sl);
        return data != null ? data.getOrCreate(id, mount) : null;
    }

    public static ViewFinderBlockEntity serverVf(ITurtleAccess turtle, TurtleSide side) {
        Level level = turtle.getLevel();
        if (!(level instanceof ServerLevel sl)) {
            return null;
        }
        UUID id = cameraId(turtle, side, true);
        if (id == null) {
            return null;
        }
        Mount mount = new Mount(sl.dimension(), turtle.getPosition(), turtle.getDirection().toYRot());
        SERVER_MOUNTS.put(id, mount);
        return ensureServerCamera(id, mount, sl);
    }

    public static UUID serverCameraId(ITurtleAccess turtle, TurtleSide side) {
        return cameraId(turtle, side, true);
    }

    public static State serverState(ITurtleAccess turtle, TurtleSide side) {
        if (!(turtle.getLevel() instanceof ServerLevel sl)) {
            return null;
        }
        UUID id = cameraId(turtle, side, true);
        if (id == null) {
            return null;
        }
        Mount mount = new Mount(sl.dimension(), turtle.getPosition(), turtle.getDirection().toYRot());
        ensureServerCamera(id, mount, sl);
        CameraData data = CameraData.get(sl);
        return data != null ? data.getOrCreate(id, mount) : null;
    }

    public static ViewFinderBlockEntity ensureServerCamera(UUID id, Mount mount, ServerLevel sl) {
        ViewFinderBlockEntity vf = SERVER_CAMS.get(id);
        boolean created = false;
        if (vf == null) {
            vf = new TurtleViewFinder(mount.pos(), VistaMod.VIEWFINDER.get().defaultBlockState());
            setUuid(vf, id);

            vf.setLevel(sl);
            CameraData data = CameraData.get(sl);
            if (data != null) {
                applyStateToVf(vf, data.getOrCreate(id, mount), mount);
            }
            SERVER_CAMS.put(id, vf);
            created = true;
        }
        GlobalPos want = GlobalPos.of(mount.dimension(), mount.pos());
        BroadcastManager broadcasts = BroadcastManager.getInstance(sl);
        if (!want.equals(broadcasts.getBroadcastOriginById(id))) {
            broadcasts.linkFeed(id, want);
        }
        if (created) {
            broadcastState(sl, id);
        }
        return vf;
    }

    private static void applyStateToVf(ViewFinderBlockEntity vf, State state, Mount mount) {
        vf.setZoomLevel(state.zoom);
        vf.setLocked(state.locked);
        if (!state.lens.isEmpty()) {
            vf.setDisplayedItem(state.lens.copy());
        }
        applyRender(vf, state, mount, mount.yawDegrees());
    }

    public static void saveAndBroadcast(ITurtleAccess turtle, TurtleSide side) {
        if (!(turtle.getLevel() instanceof ServerLevel)) {
            return;
        }
        UUID id = cameraId(turtle, side, true);
        if (id != null) {
            saveAndBroadcastCamera(id);
        }
    }

    public static void saveAndBroadcastCamera(UUID id) {
        ViewFinderBlockEntity vf = SERVER_CAMS.get(id);
        if (vf == null || !(vf.getLevel() instanceof ServerLevel sl)) {
            return;
        }
        CameraData data = CameraData.get(sl);
        if (data == null) {
            return;
        }
        State state = data.states.get(id);
        if (state == null) {
            return;
        }
        Mount mount = SERVER_MOUNTS.get(id);
        if (mount != null) {
            applyRender(vf, state, mount, headingCurrent(SERVER_HEADINGS, id, mount));
        }
        vf.setZoomLevel(state.zoom);
        vf.setLocked(state.locked);
        state.lens = vf.getDisplayedItem().copy();
        data.setDirty();
        broadcastState(sl, id);
    }

    public static void broadcastState(ServerLevel level, UUID cameraId) {
        State state = CLIENT_STATES.get(cameraId);
        CameraData data = CameraData.get(level);
        if (data != null && data.states.containsKey(cameraId)) {
            state = data.states.get(cameraId);
        }
        if (state == null) {
            return;
        }
        VistaTurtleMod.CHANNEL.sendToAllClientPlayers(new SyncTurtleCameraPacket(
                cameraId, state.localYaw, state.pitch, state.zoom, state.locked, false, state.lens.copy()));
    }

    public static void serverUnequip(ITurtleAccess turtle, TurtleSide side) {
        UUID id = cameraId(turtle, side, false);
        if (id != null) {
            serverUnequipCamera(id, turtle.getInventory(), turtle.getLevel(), turtle.getPosition());
        }
    }

    public static void serverUnequipCamera(UUID id, Container lensReturnTo, Level level, BlockPos dropPos) {
        ViewFinderBlockEntity vf = SERVER_CAMS.remove(id);
        SERVER_MOUNTS.remove(id);
        SERVER_HEADINGS.remove(id);
        if (vf != null && level instanceof ServerLevel sl) {
            ItemStack lens = vf.getDisplayedItem();
            if (!lens.isEmpty()) {
                CameraData data = CameraData.get(sl);
                if (data != null && data.states.get(id) != null) {
                    data.states.get(id).lens = ItemStack.EMPTY;
                    data.setDirty();
                }
                giveOrDrop(lensReturnTo, level, dropPos, lens.copy());
            }
            BroadcastManager.getInstance(sl).unlinkFeed(id);
            VistaTurtleMod.CHANNEL.sendToAllClientPlayers(new SyncTurtleCameraPacket(
                    id, 0.0F, 0.0F, 1, false, true, ItemStack.EMPTY));
        }
    }

    public static void giveOrDrop(Container inventory, Level level, BlockPos pos, ItemStack stack) {
        if (inventory != null) {
            for (int i = 0; i < inventory.getContainerSize(); i++) {
                if (inventory.getItem(i).isEmpty()) {
                    inventory.setItem(i, stack);
                    return;
                }
            }
        }
        level.addFreshEntity(new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, stack));
    }

    public static ViewFinderBlockEntity serverVfById(UUID id) {
        return SERVER_CAMS.get(id);
    }

    public static void clientRemove(UUID id) {
        CLIENT_CAMS.remove(id);
        CLIENT_MOUNTS.remove(id);
        CLIENT_STATES.remove(id);
        CLIENT_HEADINGS.remove(id);
    }

    public static ViewFinderBlockEntity broadcastFor(UUID feedId, boolean clientSide) {
        if (clientSide) {
            if (!CLIENT_MOUNTS.containsKey(feedId)) {
                return null;
            }
            ViewFinderBlockEntity vf = CLIENT_CAMS.get(feedId);
            if (vf == null) {
                Level level = clientLevel();
                if (level == null) {
                    return null;
                }
                vf = clientGetOrCreate(feedId, level);
            }
            return vf;
        }
        return SERVER_CAMS.get(feedId);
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
        CameraData data = CameraData.get(player.serverLevel());
        if (data == null) {
            return;
        }
        State state = data.states.get(packet.cameraId());
        if (state == null) {
            return;
        }
        state.localYaw = packet.localYaw();
        state.pitch = packet.pitch();
        state.zoom = packet.zoom();
        state.locked = packet.locked();
        if (packet.remove()) {
            vf.setCurrentUser(null);
        } else {
            vf.setCurrentUser(player.getUUID());
        }
        data.setDirty();
        broadcastState(player.serverLevel(), packet.cameraId());
    }

    public static void clientApply(SyncTurtleCameraPacket packet, Level level) {
        if (packet.remove()) {
            clientRemove(packet.cameraId());
            return;
        }
        State state = CLIENT_STATES.computeIfAbsent(packet.cameraId(), k -> new State());
        state.localYaw = packet.localYaw();
        state.pitch = packet.pitch();
        state.zoom = packet.zoom();
        state.locked = packet.locked();
        state.lens = packet.lens().copy();

        ViewFinderBlockEntity vf = clientGetOrCreate(packet.cameraId(), level);
        vf.setZoomLevel(state.zoom);
        vf.setLocked(state.locked);
        vf.setDisplayedItem(state.lens.copy());
        vf.updateClientVisualsOnLoad();
        Mount mount = CLIENT_MOUNTS.get(packet.cameraId());
        if (mount != null) {
            applyRender(vf, state, mount, headingCurrent(CLIENT_HEADINGS, packet.cameraId(), mount));
        }
    }

    public static ViewFinderBlockEntity clientGetOrCreate(UUID cameraId, Level level) {
        ViewFinderBlockEntity vf = CLIENT_CAMS.get(cameraId);
        if (vf != null) {
            if (vf.getLevel() != level) {
                vf.setLevel(level);
            }
            return vf;
        }
        Mount mount = CLIENT_MOUNTS.get(cameraId);
        BlockPos pos = mount != null ? mount.pos() : BlockPos.ZERO;
        vf = new TurtleViewFinder(pos, VistaMod.VIEWFINDER.get().defaultBlockState());
        setUuid(vf, cameraId);
        vf.setLevel(level);
        CLIENT_CAMS.put(cameraId, vf);
        CLIENT_STATES.computeIfAbsent(cameraId, k -> new State());
        return vf;
    }

    public static class CameraData extends SavedData {
        public final Map<UUID, State> states = new HashMap<>();

        public static CameraData get(ServerLevel level) {
            if (level.getServer() == null || level.getServer().overworld() == null) {
                return null;
            }
            return level.getServer().overworld().getDataStorage()
                    .computeIfAbsent(CameraData::load, CameraData::new, "ccturtlesvista_cameras");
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
        public CompoundTag save(CompoundTag tag) {
            for (Map.Entry<UUID, State> entry : states.entrySet()) {
                State s = entry.getValue();
                CompoundTag c = new CompoundTag();
                c.putFloat("yaw", s.localYaw);
                c.putFloat("pitch", s.pitch);
                c.putInt("zoom", s.zoom);
                c.putBoolean("locked", s.locked);
                if (!s.lens.isEmpty()) {
                    c.put("lens", s.lens.save(new CompoundTag()));
                }
                c.putString("dim", s.dimensionKey.location().toString());
                c.putLong("pos", s.lastPos.asLong());
                tag.put(entry.getKey().toString(), c);
            }
            return tag;
        }

        public static CameraData load(CompoundTag tag) {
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
                s.localYaw = c.getFloat("yaw");
                s.pitch = c.getFloat("pitch");
                s.zoom = c.getInt("zoom");
                s.locked = c.getBoolean("locked");
                if (c.contains("lens")) {
                    CompoundTag lensTag = c.getCompound("lens");
                    s.lens = lensTag.isEmpty() ? ItemStack.EMPTY : ItemStack.of(lensTag);
                }
                s.dimensionKey = ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
                        new net.minecraft.resources.ResourceLocation(c.getString("dim")));
                s.lastPos = BlockPos.of(c.getLong("pos"));
                data.states.put(id, s);
            }
            return data;
        }
    }
}
