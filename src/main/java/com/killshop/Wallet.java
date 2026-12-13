package com.killshop;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Личные балансы игроков, сохраняются вместе с миром. */
public class Wallet extends SavedData {
    private final Map<UUID, Long> money = new HashMap<>();

    public static Wallet get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(Wallet::load, Wallet::new, "killshop_wallet");
    }

    public long balance(UUID id) {
        return money.getOrDefault(id, (long) Catalog.settings().startBalance);
    }

    public void add(UUID id, long amount) {
        money.put(id, Math.max(0, balance(id) + amount));
        setDirty();
    }

    public void reset(UUID id) {
        money.remove(id);
        setDirty();
    }

    private static Wallet load(CompoundTag tag) {
        Wallet w = new Wallet();
        for (String key : tag.getAllKeys()) w.money.put(UUID.fromString(key), tag.getLong(key));
        return w;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        money.forEach((id, v) -> tag.putLong(id.toString(), v));
        return tag;
    }
}
