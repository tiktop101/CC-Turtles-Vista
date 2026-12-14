package com.tom.visturtle.client;

import com.tom.visturtle.CameraManager;
import com.tom.visturtle.SyncTurtleCameraPacket;
import com.tom.visturtle.VistaCameraUpgrade;
import com.tom.visturtle.VistaTurtleMod;
import dan200.computercraft.api.client.turtle.RegisterTurtleModellersEvent;
import dan200.computercraft.api.client.turtle.TurtleUpgradeModeller;
import net.mehvahdjukaar.vista.common.view_finder.ViewFinderBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid = VistaTurtleMod.MODID, value = Dist.CLIENT)
public class VistaTurtleClient {

    public VistaTurtleClient() {
        init();
    }

    private static void init() {
        CameraManager.clientLevelSupplier = () -> Minecraft.getInstance().level;
        CameraManager.clientPacketHandler = VistaTurtleClient::handleClientPacket;
    }

    private static void handleClientPacket(SyncTurtleCameraPacket packet) {
        if (packet.remove()) {
            CameraManager.clientRemove(packet.cameraId());
            return;
        }
        Level level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        ViewFinderBlockEntity vf = CameraManager.clientGetOrCreate(packet.cameraId(), level);
        vf.setTrustedInternalAttributes(packet.localRot(), packet.zoom(), packet.locked());
        vf.setDisplayedItem(packet.lens().copy());

        vf.clientSideUpdateWhenChanged(level.registryAccess());
    }

    @SubscribeEvent
    public static void onRegisterTurtleModellers(RegisterTurtleModellersEvent event) {
        init();

        ResourceLocation model = ResourceLocation.fromNamespaceAndPath("vista", "block/viewfinder");
        event.register(VistaCameraUpgrade.TYPE, TurtleUpgradeModeller.sided(model, model));
    }
}
