package com.killshop.client;

import com.killshop.KillShopMod;
import com.killshop.Network;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Кнопка «МАГАЗИН» поверх карты Kill Counter. */
@Mod.EventBusSubscriber(modid = KillShopMod.MODID, value = Dist.CLIENT)
public final class MapButton {
    static final String MAP = "com.killcounter.client.TerritoryMapScreen";
    private static final int W = 90, H = 16, Y = 3;

    private static boolean over(Screen s, double x, double y) {
        int left = (s.width - W) / 2;
        return x >= left && x < left + W && y >= Y && y < Y + H;
    }

    @SubscribeEvent
    public static void render(ScreenEvent.Render.Post event) {
        Screen s = event.getScreen();
        if (!s.getClass().getName().equals(MAP)) return;
        GuiGraphics g = event.getGuiGraphics();
        int left = (s.width - W) / 2;
        boolean hover = over(s, event.getMouseX(), event.getMouseY());
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        g.fill(left - 1, Y - 1, left + W + 1, Y + H + 1, 0xFFC9A227);
        g.fill(left, Y, left + W, Y + H, hover ? 0xFF4B5A32 : 0xFF222A18);
        g.drawCenteredString(Minecraft.getInstance().font, "МАГАЗИН", s.width / 2, Y + 4, 0xFFFFE9A8);
        g.pose().popPose();
    }

    @SubscribeEvent
    public static void click(ScreenEvent.MouseButtonPressed.Pre event) {
        Screen s = event.getScreen();
        if (event.getButton() != 0 || !s.getClass().getName().equals(MAP)) return;
        if (!over(s, event.getMouseX(), event.getMouseY())) return;
        event.setCanceled(true);
        Minecraft.getInstance().setScreen(new ShopScreen());
        Network.request("");
    }
}
