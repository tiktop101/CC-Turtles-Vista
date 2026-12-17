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
import net.mehvahdjukaar.vista.VistaMod;
import net.mehvahdjukaar.vista.common.cassette.HollowCassetteItem;
import net.mehvahdjukaar.vista.common.view_finder.ViewFinderBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public class TurtleCameraPeripheral implements IPeripheral {
    private final ITurtleAccess turtle;
    private final TurtleSide side;

    public TurtleCameraPeripheral(ITurtleAccess turtle, TurtleSide side) {
        this.turtle = turtle;
        this.side = side;
    }

    private CameraManager.State state() {
        return CameraManager.serverState(turtle, side);
    }

    private ViewFinderBlockEntity vf() {
        return CameraManager.serverVf(turtle, side);
    }

    private UUID feedId() {
        return CameraManager.serverCameraId(turtle, side);
    }

    private float turtleYaw() {
        return turtle.getDirection().toYRot();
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
        HollowCassetteItem.setLinkedFeed(stack, feedId());
        stack.getOrCreateTag().putString("ctv_turtle", cassetteName());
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
        return state().localYaw;
    }

    @LuaFunction(mainThread = true)
    public final void setLocalYaw(double yaw) {
        state().localYaw = CameraManager.norm180((float) yaw);
        CameraManager.saveAndBroadcast(turtle, side);
    }

    @LuaFunction(mainThread = true)
    public final float getPitch() {
        return state().pitch;
    }

    @LuaFunction(mainThread = true)
    public final void setPitch(double pitch) {
        state().pitch = net.minecraft.util.Mth.clamp((float) pitch, -90.0F, 90.0F);
        CameraManager.saveAndBroadcast(turtle, side);
    }

    @LuaFunction(mainThread = true)
    public final float getYaw() {
        return CameraManager.norm180(turtleYaw() + state().localYaw);
    }

    @LuaFunction(mainThread = true)
    public final void setYaw(double yaw) {
        state().localYaw = CameraManager.norm180((float) yaw - turtleYaw());
        CameraManager.saveAndBroadcast(turtle, side);
    }

    @LuaFunction(mainThread = true)
    public final int getZoom() {
        return state().zoom;
    }

    @LuaFunction(mainThread = true)
    public final void setZoom(int zoom) {
        state().zoom = net.minecraft.util.Mth.clamp(zoom, 1, ViewFinderBlockEntity.MAX_ZOOM);
        CameraManager.saveAndBroadcast(turtle, side);
    }

    @LuaFunction(mainThread = true)
    public final boolean isLocked() {
        return state().locked;
    }

    @LuaFunction(mainThread = true)
    public final void setLocked(boolean locked) {
        state().locked = locked;
        CameraManager.saveAndBroadcast(turtle, side);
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
            if (stack.isEmpty()) {
                return false;
            }

            vf.setDisplayedItem(ItemStack.EMPTY);
            if (!vf.canPlaceItem(0, stack)) {
                vf.setDisplayedItem(currentLens);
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
        CameraManager.saveAndBroadcast(turtle, side);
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
        turtle.getLevel().addFreshEntity(new ItemEntity(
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
