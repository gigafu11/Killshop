package com.killshop;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Вся проверка покупки происходит здесь, на сервере. */
public final class Shop {
    public static void buy(ServerPlayer player, String key) {
        int team = Bridge.team(player.server, player.getUUID());
        Catalog.Offer offer = Catalog.offers(team).get(key);
        Wallet wallet = Wallet.get(player.server);
        String message;
        int minutes = offer == null ? 0 : Catalog.cooldown(key);
        // Ключ задержки: фракция + сам товар
        String cooldownKey = offer == null ? "" : team + ":" + key.substring(key.indexOf('/') + 1);
        long now = player.server.overworld().getGameTime();
        long wait = wallet.cooldownEnd(cooldownKey) - now;
        if (!player.isAlive() || player.isSpectator()) {
            message = "§cСейчас покупать нельзя";
        } else if (offer == null) {
            message = "§cТовар недоступен";
        } else if (minutes > 0 && wait > 0) {
            message = "§cСнова для вашей фракции через " + (wait / 1200 + 1) + " мин";
        } else if (wallet.balance(player.getUUID()) < offer.price()) {
            message = "§cНедостаточно монет";
        } else if (!fits(player, offer.stack(), offer.count())) {
            message = "§cНет места в инвентаре";
        } else {
            wallet.add(player.getUUID(), -offer.price());
            if (minutes > 0) wallet.setCooldown(cooldownKey, now + minutes * 1200L);
            int left = offer.count();
            while (left > 0) {
                ItemStack part = offer.stack().copy();
                part.setCount(Math.min(left, part.getMaxStackSize()));
                left -= part.getCount();
                player.getInventory().add(part);
            }
            player.containerMenu.broadcastChanges();
            message = "§aКуплено: " + offer.stack().getHoverName().getString();
        }
        Network.sendShop(player, message);
    }

    private static boolean fits(ServerPlayer player, ItemStack stack, int count) {
        int room = 0;
        for (ItemStack slot : player.getInventory().items) {
            if (slot.isEmpty()) room += stack.getMaxStackSize();
            else if (ItemStack.isSameItemSameTags(slot, stack)) room += slot.getMaxStackSize() - slot.getCount();
            if (room >= count) return true;
        }
        return false;
    }
}
