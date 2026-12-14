package com.tom.visturtle;

import java.util.UUID;
import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.api.turtle.AbstractTurtleUpgrade;
import dan200.computercraft.api.turtle.ITurtleAccess;
import dan200.computercraft.api.turtle.TurtleSide;
import dan200.computercraft.api.turtle.TurtleUpgradeType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public class VistaCameraUpgrade extends AbstractTurtleUpgrade {

    public VistaCameraUpgrade(ResourceLocation id, ItemStack stack) {
        super(id, TurtleUpgradeType.PERIPHERAL, stack);
    }

    @Override
    public @Nullable IPeripheral createPeripheral(ITurtleAccess turtle, TurtleSide side) {
        return new TurtleCameraPeripheral(turtle, side);
    }

    @Override
    public void update(ITurtleAccess turtle, TurtleSide side) {
        CameraManager.update(turtle, side);
    }

    @Override
    public CompoundTag getUpgradeData(ItemStack stack) {
        CompoundTag out = new CompoundTag();
        CompoundTag tag = stack.getTag();
        if (tag != null && tag.contains(VistaTurtleMod.NBT_KEY)) {
            out.putUUID(VistaTurtleMod.NBT_KEY, tag.getUUID(VistaTurtleMod.NBT_KEY));
        }
        return out;
    }

    @Override
    public ItemStack getUpgradeItem(CompoundTag upgradeData) {
        ItemStack stack = getCraftingItem().copy();
        if (upgradeData != null && upgradeData.contains(VistaTurtleMod.NBT_KEY)) {
            stack.getOrCreateTag().putUUID(VistaTurtleMod.NBT_KEY, upgradeData.getUUID(VistaTurtleMod.NBT_KEY));
        }
        return stack;
    }

    @Override
    public boolean isItemSuitable(ItemStack stack) {
        return stack.getItem() == getCraftingItem().getItem();
    }

    public static UUID uuidFromTag(CompoundTag tag) {
        return tag != null && tag.contains(VistaTurtleMod.NBT_KEY) ? tag.getUUID(VistaTurtleMod.NBT_KEY) : null;
    }
}
