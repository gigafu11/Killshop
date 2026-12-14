package com.killshop;

import net.minecraft.server.MinecraftServer;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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

    /** Все игроки фракции (в том числе офлайн), известные Kill Counter. */
    public static List<UUID> members(MinecraftServer server, int team) {
        List<UUID> out = new ArrayList<>();
        try {
            Class<?> c = Class.forName("com.killcounter.data.KillData");
            Object data = c.getMethod("get", MinecraftServer.class).invoke(null, server);
            for (Map.Entry<?, ?> e : ((Map<?, ?>) c.getMethod("all").invoke(data)).entrySet()) {
                if (e.getValue().getClass().getField("team").getInt(e.getValue()) == team) out.add((UUID) e.getKey());
            }
        } catch (Exception e) {
            warn(e);
        }
        return out;
    }

    /**
     * Чанки баз (те же ключи, что и в owners()). Читаем из TerritoryData первый найденный
     * метод bases / baseChunks / flags — Map (берутся ключи-Long) или Collection<Long>.
     */
    public static Set<Long> bases(MinecraftServer server) {
        Set<Long> out = new HashSet<>();
        try {
            Class<?> c = Class.forName("com.killcounter.data.TerritoryData");
            Object data = c.getMethod("get", MinecraftServer.class).invoke(null, server);
            for (String name : new String[]{"bases", "baseChunks", "flags"}) {
                Object r;
                try {
                    r = c.getMethod(name).invoke(data);
                } catch (NoSuchMethodException skip) {
                    continue;
                }
                Collection<?> items = r instanceof Map<?, ?> m ? m.keySet() : r instanceof Collection<?> col ? col : List.of();
                for (Object o : items) if (o instanceof Long l) out.add(l);
                if (out.isEmpty() && r instanceof Map<?, ?> m) for (Object o : m.values()) if (o instanceof Long l) out.add(l);
                return out;
            }
            warn(new NoSuchMethodException("TerritoryData: нет bases()/baseChunks()/flags() — награда за базу отключена"));
        } catch (Exception e) {
            warn(e);
        }
        return out;
    }

    private static void warn(Exception e) {
        if (!warned) {
            warned = true;
            e.printStackTrace();
        }
    }
}
