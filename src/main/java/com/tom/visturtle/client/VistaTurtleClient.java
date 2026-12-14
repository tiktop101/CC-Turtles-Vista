package com.tom.visturtle.client;

import com.tom.visturtle.CameraManager;
import com.tom.visturtle.SyncTurtleCameraPacket;
import com.tom.visturtle.VistaTurtleMod;
import dan200.computercraft.api.client.turtle.RegisterTurtleModellersEvent;
import dan200.computercraft.api.client.turtle.TurtleUpgradeModeller;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = VistaTurtleMod.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public class VistaTurtleClient {

    public VistaTurtleClient() {
        init();
    }

    private static void init() {
        CameraManager.clientLevelSupplier = () -> Minecraft.getInstance().level;
        CameraManager.clientPacketHandler = VistaTurtleClient::handleClientPacket;
    }

    private static void handleClientPacket(SyncTurtleCameraPacket packet) {
        Minecraft.getInstance().execute(() -> {
            if (Minecraft.getInstance().level != null) {
                CameraManager.clientApply(packet, Minecraft.getInstance().level);
            }
        });
    }

    @SubscribeEvent
    public static void onRegisterTurtleModellers(RegisterTurtleModellersEvent event) {
        init();
        ResourceLocation model = new ResourceLocation("vista", "block/viewfinder");
        event.register(VistaTurtleMod.SERIALISER, TurtleUpgradeModeller.sided(model, model));
    }
}
