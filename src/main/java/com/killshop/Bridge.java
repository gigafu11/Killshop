package com.killshop;

import net.minecraft.server.MinecraftServer;

import java.util.Map;
import java.util.UUID;

/** Только ЧТЕНИЕ данных Kill Counter. Ничего в нём не меняет. */
public final class Bridge {
    private static boolean warned;

    /** 0 = Рубеж, 1 = Эгида, -1 = не в команде. */
    public static int team(MinecraftServer server, UUID id) {
        try {
            Class<?> c = Class.forName("com.killcounter.data.KillData");
            Object data = c.getMethod("get", MinecraftServer.class).invoke(null, server);
            Object stat = ((Map<?, ?>) c.getMethod("all").invoke(data)).get(id);
            return stat == null ? -1 : stat.getClass().getField("team").getInt(stat);
        } catch (Exception e) {
            warn(e);
            return -1;
        }
    }

    @SuppressWarnings("unchecked")
    public static Map<Long, Integer> owners(MinecraftServer server) {
        try {
            Class<?> c = Class.forName("com.killcounter.data.TerritoryData");
            Object data = c.getMethod("get", MinecraftServer.class).invoke(null, server);
            return (Map<Long, Integer>) c.getMethod("owners").invoke(data);
        } catch (Exception e) {
            warn(e);
            return Map.of();
        }
    }

    /** Чанки-базы: ключ чанка -> чья база. */
    @SuppressWarnings("unchecked")
    public static Map<Long, Integer> bases(MinecraftServer server) {
        try {
            Class<?> c = Class.forName("com.killcounter.data.TerritoryData");
            Object data = c.getMethod("get", MinecraftServer.class).invoke(null, server);
            return (Map<Long, Integer>) c.getMethod("bases").invoke(data);
        } catch (Exception e) {
            warn(e);
            return Map.of();
        }
    }

    private static void warn(Exception e) {
        if (!warned) {
            warned = true;
            e.printStackTrace();
        }
    }
}
