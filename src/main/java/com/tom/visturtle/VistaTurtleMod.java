package com.tom.visturtle;

import java.util.UUID;
import net.mehvahdjukaar.moonlight.api.platform.RegHelper;
import net.mehvahdjukaar.vista.VistaMod;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import dan200.computercraft.api.turtle.ITurtleUpgrade;
import dan200.computercraft.api.upgrades.UpgradeType;

@Mod(VistaTurtleMod.MODID)
public class VistaTurtleMod {
    public static final String MODID = "ccturtlesvista";

    public static final DeferredRegister<DataComponentType<?>> COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, MODID);
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<UUID>> CAMERA_ID = COMPONENTS.register("camera_id",
            () -> DataComponentType.<UUID>builder()
                    .persistent(UUIDUtil.CODEC)
                    .networkSynchronized(UUIDUtil.STREAM_CODEC)
                    .cacheEncoding()
                    .build());

    public static final DeferredRegister<UpgradeType<? extends ITurtleUpgrade>> TURTLE_TYPES =
            DeferredRegister.create(ITurtleUpgrade.typeRegistry(), MODID);
    public static final DeferredHolder<UpgradeType<? extends ITurtleUpgrade>, UpgradeType<VistaCameraUpgrade>> CAMERA_TYPE =
            TURTLE_TYPES.register("camera", () -> VistaCameraUpgrade.TYPE);

    public VistaTurtleMod(IEventBus modBus) {
        COMPONENTS.register(modBus);
        TURTLE_TYPES.register(modBus);
        modBus.addListener(VistaTurtleMod::onRegisterPayloads);
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) ->
                CameraManager.pruneOrphans(event.getServer()));

        RegHelper.register(
                ResourceLocation.fromNamespaceAndPath(MODID, "turtle_location"),
                () -> TurtleBroadcastLocation.TYPE,
                VistaMod.BROADCAST_LOCATION_REGISTRY.key());
    }

    private static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playBidirectional(
                SyncTurtleCameraPacket.TYPE,
                SyncTurtleCameraPacket.STREAM_CODEC,
                SyncTurtleCameraPacket::handle);
    }
}
