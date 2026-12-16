package com.tom.visturtle;

import dan200.computercraft.api.turtle.TurtleUpgradeSerialiser;
import net.mehvahdjukaar.moonlight.api.platform.network.ChannelHandler;
import net.mehvahdjukaar.moonlight.api.platform.network.NetworkDir;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.RegisterEvent;

@Mod(VistaTurtleMod.MODID)
public class VistaTurtleMod {
    public static final String MODID = "ccturtlesvista";
    public static final String NBT_KEY = "ccturtlesvista_camera_id";

    public static final TurtleUpgradeSerialiser<VistaCameraUpgrade> SERIALISER =
            TurtleUpgradeSerialiser.simpleWithCustomItem(VistaCameraUpgrade::new);

    public static ChannelHandler CHANNEL;

    public VistaTurtleMod() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        modBus.addListener((RegisterEvent event) -> event.register(
                TurtleUpgradeSerialiser.registryId(),
                new ResourceLocation(MODID, "camera"),
                () -> SERIALISER));

        CHANNEL = ChannelHandler.builder("ccturtlesvista")
                .register(NetworkDir.BOTH, SyncTurtleCameraPacket.class, SyncTurtleCameraPacket::new)
                .build();

        MinecraftForge.EVENT_BUS.addListener((TickEvent.ServerTickEvent event) -> {
            if (event.phase == TickEvent.Phase.END) {
                CameraManager.pruneOrphans(event.getServer());
            }
        });
    }

    public static ResourceLocation res(String path) {
        return new ResourceLocation(MODID, path);
    }
}
