package com.tom.visturtle;

import java.util.UUID;
import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.api.turtle.AbstractTurtleUpgrade;
import dan200.computercraft.api.turtle.ITurtleAccess;
import dan200.computercraft.api.turtle.TurtleSide;
import dan200.computercraft.api.turtle.TurtleUpgradeType;
import dan200.computercraft.api.upgrades.UpgradeType;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public class VistaCameraUpgrade extends AbstractTurtleUpgrade {

    public static final UpgradeType<VistaCameraUpgrade> TYPE =
            UpgradeType.simpleWithCustomItem(VistaCameraUpgrade::new);

    public VistaCameraUpgrade(ItemStack stack) {
        super(TurtleUpgradeType.PERIPHERAL, "upgrade." + VistaTurtleMod.MODID + ".camera.adjective", stack);
    }

    @Override
    public UpgradeType<VistaCameraUpgrade> getType() {
        return TYPE;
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
    public DataComponentPatch getUpgradeData(ItemStack stack) {
        UUID id = stack.get(VistaTurtleMod.CAMERA_ID.get());
        if (id == null) {
            return DataComponentPatch.EMPTY;
        }
        return DataComponentPatch.builder().set(VistaTurtleMod.CAMERA_ID.get(), id).build();
    }

    @Override
    public ItemStack getUpgradeItem(DataComponentPatch upgradeData) {
        ItemStack stack = getCraftingItem().copy();

        java.util.Optional<? extends UUID> opt = upgradeData.get(VistaTurtleMod.CAMERA_ID.get());
        if (opt != null) {
            opt.ifPresent(id -> stack.set(VistaTurtleMod.CAMERA_ID.get(), id));
        }
        return stack;
    }

    @Override
    public boolean isItemSuitable(ItemStack stack) {

        return stack.getItem() == getCraftingItem().getItem();
    }
}
