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
    /** ключ события -> тик, до которого повторная награда не выдаётся */
    private static final Map<String, Long> recent = new HashMap<>();

    private static boolean firstTime(MinecraftServer server, String key, int minutes) {
        long now = server.overworld().getGameTime();
        if (recent.getOrDefault(key, 0L) > now) return false;
        recent.put(key, now + minutes * 1200L);
        return true;
    }

    @SubscribeEvent
    public static void started(ServerStartedEvent event) {
        lastOwners = null;
        recent.clear();
        Catalog.reload();
    }

    @SubscribeEvent
    public static void death(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer victim)) return;
        if (!(event.getSource().getEntity() instanceof ServerPlayer killer) || killer == victim) return;
        int a = Bridge.team(killer.server, killer.getUUID());
        int b = Bridge.team(victim.server, victim.getUUID());
        if (a < 0 || b < 0 || a == b) return;
        Catalog.Settings s = Catalog.settings();
        boolean fresh = firstTime(killer.server, "kill:" + killer.getUUID() + victim.getUUID(), s.repeatKillMinutes);
        int share = fresh ? s.killTeamShare : Math.max(0, s.repeatKillReward / 5);
        for (ServerPlayer p : killer.server.getPlayerList().getPlayers()) {
            if (p == killer || Bridge.team(p.server, p.getUUID()) != a) continue;
            reward(p, share, "за убийство союзника");
        }
        reward(killer, fresh ? s.killReward : s.repeatKillReward, "за врага");
    }

    /** Раз в секунду смотрим, какие чанки сменили владельца, и платим тем, кто в них стоит. */
    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || ++ticks % 20 != 0) return;
        MinecraftServer server = event.getServer();
        Map<Long, Integer> now = new HashMap<>(Bridge.owners(server));
        Catalog.Settings s = Catalog.settings();
        if (s.salaryMinutes > 0 && ticks % (s.salaryMinutes * 1200) == 0) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (Bridge.team(server, p.getUUID()) >= 0) reward(p, s.salary, "жалованье");
            }
        }
        if (lastOwners != null) {
            payBases(server, now, s);
            payChunks(server, now, s);
        }
        lastOwners = now;
    }

    /** Вражеская база сменила владельца: награда всей фракции, где бы игроки ни стояли. */
    private static void payBases(MinecraftServer server, Map<Long, Integer> now, Catalog.Settings s) {
        Bridge.bases(server).forEach((chunk, home) -> {
            Integer owner = now.get(chunk);
            if (owner == null || owner.equals(home) || owner.equals(lastOwners.get(chunk))) return;
            if (!firstTime(server, "base:" + owner + ":" + chunk, s.baseCooldownMinutes)) return;
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (Bridge.team(server, p.getUUID()) == owner) reward(p, s.baseReward, "за захват базы");
            }
        });
    }

    /** Чанк перешёл к команде: платим всем её игрокам, стоявшим в чанке ещё и добавку. */
    private static void payChunks(MinecraftServer server, Map<Long, Integer> now, Catalog.Settings s) {
        Map<Long, Integer> bases = Bridge.bases(server);
        now.forEach((chunk, owner) -> {
            if (owner.equals(lastOwners.get(chunk)) || bases.containsKey(chunk)) return;
            boolean enemy = lastOwners.get(chunk) != null;
            if (!firstTime(server, "chunk:" + owner + ":" + chunk, s.recaptureCooldownMinutes)) return;
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (Bridge.team(server, p.getUUID()) != owner) continue;
                boolean standing = false;
                if (p.level().dimension() == Level.OVERWORLD && p.isAlive() && !p.isSpectator()) {
                    // Ключ такой же, как у Kill Counter (ChunkKey.of): X в старших битах, Z в младших.
                    ChunkPos pos = new ChunkPos(p.blockPosition());
                    standing = ((((long) pos.x) << 32) | (pos.z & 0xFFFFFFFFL)) == chunk;
                }
                reward(p, (enemy ? s.captureEnemyReward : s.captureReward) + (standing ? s.captureStandingBonus : 0), enemy ? "за отбитый чанк" : "за захват чанка");
            }
        });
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
                            Wallet.get(c.getSource().getServer()).clearCooldowns();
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
