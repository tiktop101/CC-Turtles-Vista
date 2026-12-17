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

    private static boolean tooltipRegistered;

    private static void init() {
        CameraManager.clientLevelSupplier = () -> Minecraft.getInstance().level;
        CameraManager.clientPacketHandler = VistaTurtleClient::handleClientPacket;
        if (!tooltipRegistered) {
            tooltipRegistered = true;
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(VistaTurtleClient::onTooltip);
        }
    }

    private static void onTooltip(net.neoforged.neoforge.event.entity.player.ItemTooltipEvent event) {
        net.minecraft.world.item.ItemStack stack = event.getItemStack();
        if (!stack.is(net.mehvahdjukaar.vista.VistaMod.HOLLOW_CASSETTE.get()))
            return;
        net.minecraft.world.item.component.CustomData data = stack
                .get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        if (data == null)
            return;
        String turtle = data.copyTag().getString("ctv_turtle");
        if (turtle.isEmpty())
            return;
        java.util.UUID feed = stack.get(net.mehvahdjukaar.vista.VistaMod.LINKED_FEED_COMPONENT.get());
        if (feed == null)
            return;
        String ciphered = ciphered(feed);
        java.util.List<net.minecraft.network.chat.Component> lines = event.getToolTip();
        int index = -1;
        for (int i = lines.size() - 1; i >= 0; i--) {
            if (lines.get(i).getString().contains(ciphered)) {
                index = i;
                break;
            }
        }
        if (index < 0 && lines.size() > 1)
            index = lines.size() - 1;
        if (index >= 0)
            lines.set(index, net.minecraft.network.chat.Component.literal("Linked to " + turtle)
                    .withStyle(net.minecraft.ChatFormatting.GRAY));
    }

    private static String ciphered(java.util.UUID feedId) {
        net.minecraft.util.RandomSource random = net.minecraft.util.RandomSource.create(
                feedId.getMostSignificantBits() ^ feedId.getLeastSignificantBits());
        StringBuilder word = new StringBuilder(5);
        for (int i = 0; i < 5; i++)
            word.append((char) (97 + random.nextInt(26)));
        return word.toString();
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
