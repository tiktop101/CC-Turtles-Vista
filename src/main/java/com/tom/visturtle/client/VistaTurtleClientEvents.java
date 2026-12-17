package com.tom.visturtle.client;

import com.tom.visturtle.VistaTurtleMod;
import net.mehvahdjukaar.vista.VistaMod;
import net.mehvahdjukaar.vista.common.cassette.HollowCassetteItem;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = VistaTurtleMod.MODID, value = Dist.CLIENT)
public final class VistaTurtleClientEvents {
    private VistaTurtleClientEvents() {}

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (!stack.is(VistaMod.HOLLOW_CASSETTE.get()) || stack.getTag() == null)
            return;
        String turtle = stack.getTag().getString("ctv_turtle");
        if (turtle.isEmpty())
            return;
        UUID feed = HollowCassetteItem.getLinkedFeed(stack);
        if (feed == null)
            return;
        String ciphered = ciphered(feed);
        List<Component> lines = event.getToolTip();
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
            lines.set(index, Component.literal("Linked to " + turtle).withStyle(ChatFormatting.GRAY));
    }

    private static String ciphered(UUID feedId) {
        RandomSource random = RandomSource.create(
                feedId.getMostSignificantBits() ^ feedId.getLeastSignificantBits());
        StringBuilder word = new StringBuilder(5);
        for (int i = 0; i < 5; i++)
            word.append((char) (97 + random.nextInt(26)));
        return word.toString();
    }
}
