package com.killshop;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;

@Mod.EventBusSubscriber(modid = KillShopMod.MODID)
public final class ServerEvents {
    private static Map<Long, Integer> lastOwners;
    private static int ticks;

    @SubscribeEvent
    public static void started(ServerStartedEvent event) {
        lastOwners = null;
        Catalog.reload();
    }

    @SubscribeEvent
    public static void death(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer victim)) return;
        if (!(event.getSource().getEntity() instanceof ServerPlayer killer) || killer == victim) return;
        int a = Bridge.team(killer.server, killer.getUUID());
        int b = Bridge.team(victim.server, victim.getUUID());
        if (a < 0 || b < 0 || a == b) return;
        reward(killer, Catalog.settings().killReward, "за врага");
    }

    /** Раз в секунду смотрим, какие чанки сменили владельца, и платим тем, кто в них стоит. */
    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || ++ticks % 20 != 0) return;
        MinecraftServer server = event.getServer();
        Map<Long, Integer> now = new HashMap<>(Bridge.owners(server));
        if (lastOwners != null) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (p.level().dimension() != Level.OVERWORLD || !p.isAlive() || p.isSpectator()) continue;
                // Ключ такой же, как у Kill Counter (ChunkKey.of): X в старших битах, Z в младших.
                ChunkPos pos = new ChunkPos(p.blockPosition());
                long chunk = ((long) pos.x << 32) | (pos.z & 0xFFFFFFFFL);
                Integer owner = now.get(chunk);
                if (owner == null || owner.equals(lastOwners.get(chunk))) continue;
                if (owner == Bridge.team(server, p.getUUID())) reward(p, Catalog.settings().captureReward, "за захват");
            }
        }
        lastOwners = now;
    }

    private static void reward(ServerPlayer p, int amount, String why) {
        if (amount <= 0) return;
        Wallet.get(p.server).add(p.getUUID(), amount);
        p.displayClientMessage(Component.literal("§6+" + amount + " монет " + why), true);
    }

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("shop")
                .then(Commands.literal("balance").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    long money = Wallet.get(p.server).balance(p.getUUID());
                    c.getSource().sendSuccess(() -> Component.literal("Баланс: " + money), false);
                    return 1;
                }))
                .then(Commands.literal("reload").requires(s -> s.hasPermission(2)).executes(c -> {
                    Catalog.reload();
                    c.getSource().sendSuccess(() -> Component.literal("Каталог перечитан"), true);
                    return 1;
                }))
                .then(Commands.literal("reset").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("players", EntityArgument.players()).executes(c -> {
                            var players = EntityArgument.getPlayers(c, "players");
                            for (ServerPlayer p : players) Wallet.get(p.server).reset(p.getUUID());
                            c.getSource().sendSuccess(() -> Component.literal("Баланс сброшен на "
                                    + Catalog.settings().startBalance + ", игроков: " + players.size()), true);
                            return players.size();
                        })))
                .then(Commands.literal("give").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("amount", IntegerArgumentType.integer()).executes(c -> {
                                    ServerPlayer p = EntityArgument.getPlayer(c, "player");
                                    int amount = IntegerArgumentType.getInteger(c, "amount");
                                    Wallet.get(p.server).add(p.getUUID(), amount);
                                    c.getSource().sendSuccess(() -> Component.literal("Начислено: " + amount), true);
                                    return 1;
                                })))));
    }
}
