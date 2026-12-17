package com.tom.visturtle;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.lua.MethodResult;
import dan200.computercraft.api.peripheral.IComputerAccess;
import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.api.turtle.ITurtleAccess;
import dan200.computercraft.api.turtle.TurtleSide;
import net.mehvahdjukaar.moonlight.api.util.math.EntityAngles;
import net.mehvahdjukaar.vista.VistaMod;
import net.mehvahdjukaar.vista.common.view_finder.ViewFinderBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public class TurtleCameraPeripheral implements IPeripheral {
    private final ITurtleAccess turtle;
    private final TurtleSide side;

    public TurtleCameraPeripheral(ITurtleAccess turtle, TurtleSide side) {
        this.turtle = turtle;
        this.side = side;
    }

    private ViewFinderBlockEntity vf() {
        return CameraManager.serverVf(turtle, side);
    }

    private UUID feedId() {
        return CameraManager.serverCameraId(turtle, side);
    }

    private ServerLevel serverLevel() {
        return (ServerLevel) turtle.getLevel();
    }

    private void applyAim(float pitch, float yaw) {
        ViewFinderBlockEntity vf = vf();
        vf.setLocalOrientation(EntityAngles.of(pitch, yaw).toQuaternion());
        CameraManager.saveAim(vf, feedId(), serverLevel());
        vf.syncToClients();
    }

    private EntityAngles localAngles() {
        return EntityAngles.fromQuaternion(vf().getLocalOrientation(1.0F));
    }

    private static float norm180(float deg) {
        float d = deg % 360.0F;
        if (d <= -180.0F) {
            d += 360.0F;
        } else if (d > 180.0F) {
            d -= 360.0F;
        }
        return d;
    }

    private float turtleYaw() {
        return EntityAngles.fromDirection(turtle.getDirection()).yaw();
    }

    @LuaFunction(mainThread = true)
    public final String getFeedId() {
        return feedId().toString();
    }

    @LuaFunction(mainThread = true)
    public final boolean linkCassette(Optional<Integer> slot) throws LuaException {
        Container inventory = turtle.getInventory();
        int index;
        if (slot.isPresent()) {
            int luaSlot = slot.get();
            if (luaSlot < 1 || luaSlot > inventory.getContainerSize()) {
                throw new LuaException("slot must be between 1 and " + inventory.getContainerSize());
            }
            index = luaSlot - 1;
        } else {
            index = turtle.getSelectedSlot();
        }
        ItemStack stack = inventory.getItem(index);
        if (stack.isEmpty() || stack.getItem() != VistaMod.HOLLOW_CASSETTE.get()) {
            return false;
        }
        stack.set(VistaMod.LINKED_FEED_COMPONENT.get(), feedId());
        net.minecraft.world.item.component.CustomData data = stack.getOrDefault(
                net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                net.minecraft.world.item.component.CustomData.EMPTY);
        stack.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                data.update(tag -> tag.putString("ctv_turtle", cassetteName())));
        inventory.setItem(index, stack);
        return true;
    }

    private String cassetteName() {
        dan200.computercraft.shared.turtle.blocks.TurtleBlockEntity be = null;
        if (turtle.getLevel() != null
                && turtle.getLevel().getBlockEntity(turtle.getPosition()) instanceof dan200.computercraft.shared.turtle.blocks.TurtleBlockEntity found) {
            be = found;
        } else if (turtle instanceof dan200.computercraft.shared.turtle.blocks.TurtleBlockEntity direct) {
            be = direct;
        }
        if (be != null) {
            String label = be.getLabel();
            if (label != null && !label.isBlank()) {
                return "Turtle " + label;
            }
            return "Turtle #" + be.getComputerID();
        }
        return "Turtle camera";
    }

    @LuaFunction(mainThread = true)
    public final float getLocalYaw() {
        return localAngles().yaw();
    }

    @LuaFunction(mainThread = true)
    public final void setLocalYaw(double yaw) {
        EntityAngles angles = localAngles();
        applyAim(angles.pitch(), norm180((float) yaw));
    }

    @LuaFunction(mainThread = true)
    public final float getPitch() {
        return localAngles().pitch();
    }

    @LuaFunction(mainThread = true)
    public final void setPitch(double pitch) {
        EntityAngles angles = localAngles();
        applyAim((float) Math.clamp(pitch, -90.0, 90.0), angles.yaw());
    }

    @LuaFunction(mainThread = true)
    public final float getYaw() {
        return norm180(turtleYaw() + localAngles().yaw());
    }

    @LuaFunction(mainThread = true)
    public final void setYaw(double yaw) {
        EntityAngles angles = localAngles();
        applyAim(angles.pitch(), norm180((float) yaw - turtleYaw()));
    }

    @LuaFunction(mainThread = true)
    public final int getZoom() {
        return vf().getZoomLevel();
    }

    @LuaFunction(mainThread = true)
    public final void setZoom(int zoom) {
        ViewFinderBlockEntity vf = vf();
        vf.setZoomLevel(Math.clamp(zoom, 1, ViewFinderBlockEntity.MAX_ZOOM));
        CameraManager.saveAim(vf, feedId(), serverLevel());
        vf.syncToClients();
    }

    @LuaFunction(mainThread = true)
    public final boolean isLocked() {
        return vf().isLocked();
    }

    @LuaFunction(mainThread = true)
    public final void setLocked(boolean locked) {
        ViewFinderBlockEntity vf = vf();
        vf.setLocked(locked);
        CameraManager.saveAim(vf, feedId(), serverLevel());
        vf.syncToClients();
    }

    @LuaFunction(mainThread = true)
    public final String getLens() {
        ItemStack lens = vf().getDisplayedItem();
        if (lens.isEmpty()) {
            return "";
        }
        return BuiltInRegistries.ITEM.getKey(lens.getItem()).toString();
    }

    @LuaFunction(mainThread = true)
    public final boolean setLens(Optional<Integer> slot) throws LuaException {
        ViewFinderBlockEntity vf = vf();
        Container inventory = turtle.getInventory();
        ItemStack currentLens = vf.getDisplayedItem().copy();

        if (slot.isEmpty()) {
            if (currentLens.isEmpty()) {
                return true;
            }
            vf.setDisplayedItem(ItemStack.EMPTY);
            returnLens(inventory, currentLens);
        } else {
            int luaSlot = slot.get();
            if (luaSlot < 1 || luaSlot > inventory.getContainerSize()) {
                throw new LuaException("slot must be between 1 and " + inventory.getContainerSize());
            }
            int index = luaSlot - 1;
            ItemStack stack = inventory.getItem(index);
            if (stack.isEmpty() || !ViewFinderBlockEntity.isLens(stack)) {
                return false;
            }
            ItemStack newLens = stack.copyWithCount(1);
            stack.shrink(1);
            inventory.setItem(index, stack);
            vf.setDisplayedItem(newLens);
            if (!currentLens.isEmpty()) {
                returnLens(inventory, currentLens);
            }
        }
        CameraManager.saveAim(vf, feedId(), serverLevel());
        vf.syncToClients();
        return true;
    }

    private void returnLens(Container inventory, ItemStack lens) {
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            if (inventory.getItem(i).isEmpty()) {
                inventory.setItem(i, lens);
                return;
            }
        }
        BlockPos pos = turtle.getPosition();
        turtle.getLevel().addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(
                turtle.getLevel(), pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, lens));
    }

    @LuaFunction(mainThread = true)
    public final MethodResult getPosition() {
        BlockPos pos = turtle.getPosition();
        return MethodResult.of(pos.getX(), pos.getY(), pos.getZ());
    }

    @LuaFunction(mainThread = true)
    public final String getDirection() {
        return turtle.getDirection().getName();
    }

    @Override
    public String getType() {
        return "vista_turtle_camera";
    }

    @Override
    public Object getTarget() {
        return turtle;
    }

    @Override
    public void detach(IComputerAccess computer) {
        try {
            if (!(turtle.getUpgrade(side) instanceof VistaCameraUpgrade)) {
                CameraManager.serverUnequip(turtle, side);
            }
        } catch (Exception ignored) {

        }
    }

    @Override
    public boolean equals(@Nullable IPeripheral other) {
        if (other == this) {
            return true;
        }
        if (other instanceof TurtleCameraPeripheral that) {
            return turtle == that.turtle && side == that.side;
        }
        return false;
    }

    @Override
    public int hashCode() {
        return Objects.hash(System.identityHashCode(turtle), side);
    }
}
