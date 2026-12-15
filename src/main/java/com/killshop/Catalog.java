package com.killshop;

import com.google.gson.Gson;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.registries.ForgeRegistries;

import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public final class Catalog {
    public static class Settings {
        public int startBalance = 3500;
        public int killReward = 250;           // тому, кто убил
        public int killTeamShare = 60;          // каждому союзнику за чужое убийство
        public int repeatKillReward = 50;       // тот же игрок убит снова слишком быстро
        public int repeatKillMinutes = 3;
        public int captureReward = 180;         // КАЖДОМУ в команде за чанк, который был ничьим
        public int captureEnemyReward = 500;    // КАЖДОМУ в команде за чанк, отбитый у врага
        public int captureStandingBonus = 20;   // добавка тем, кто стоял в чанке
        public int recaptureCooldownMinutes = 15; // за тот же чанк повторно не платим
        public int baseReward = 3000;           // всей фракции за захват вражеской базы
        public int baseCooldownMinutes = 30;
        public int salary = 80;                 // всем игрокам в команде
        public int salaryMinutes = 5;
        public int taczAmmoCount = 30;
        public int taczAmmoPrice = 60;
        public int attachmentPrice = 250;
        /** Цена брони при price = 0: base + защита² * defense + твёрдость * toughness */
        public int armorBasePrice = 80;
        public int armorDefensePrice = 30;
        public int armorToughnessPrice = 150;
    }

    /** Одна строка config/killshop/catalog.json */
    public static class Entry {
        public String category;            // weapon, ammo, armor, vehicle, food, gear, blocks
        public String faction = "all";     // rubezh, egida, all
        public String type = "item";       // item, gun (TaCZ), vehicle (Superb Warfare)
        public String id;                  // можно "мод1:предмет|мод2:предмет"
        public String nbt;
        public int count = 1;
        public int price;
        public boolean enabled = true;
        public int cooldown;       // минут между покупками на всю фракцию
    }

    private static class File {
        Settings settings = new Settings();
        List<Entry> items = new ArrayList<>();
    }

    /** Готовый товар: то, что реально есть в установленных модах. */
    public record Offer(String key, String category, int price, ItemStack stack, int count, String ammoKey) {}

    private static File file;

    public static Settings settings() {
        if (file == null) reload();
        return file.settings;
    }

    public static void reload() {
        Path path = FMLPaths.CONFIGDIR.get().resolve("killshop").resolve("catalog_v11.json");
        try {
            if (!Files.exists(path)) {
                Files.createDirectories(path.getParent());
                try (InputStream in = Catalog.class.getResourceAsStream("/killshop/catalog.json")) {
                    Files.copy(in, path);
                }
            }
            try (Reader r = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                file = new Gson().fromJson(r, File.class);
            }
        } catch (Exception e) {
            System.err.println("[killshop] Ошибка в catalog_v5.json: " + e);
            if (file == null) file = new File();
        }
    }

    public static int cooldown(String key) {
        int slash = key.indexOf('/');
        try {
            return file.items.get(Integer.parseInt(key.substring(0, slash))).cooldown;
        } catch (Exception e) {
            return 0; // патроны и обвесы без задержки
        }
    }

    /** Товары, доступные фракции (0 = Рубеж, 1 = Эгида). */
    public static Map<String, Offer> offers(int team) {
        settings();
        Map<String, Offer> out = new LinkedHashMap<>();
        if (team != 0 && team != 1) return out;
        String faction = team == 0 ? "rubezh" : "egida";
        List<Offer> ammo = new ArrayList<>();
        for (int i = 0; i < file.items.size(); i++) {
            Entry e = file.items.get(i);
            if (e == null || !e.enabled || e.price < 0 || e.id == null || e.category == null) continue;
            if (!"all".equals(e.faction) && !faction.equals(e.faction)) continue;
            try {
                ItemStack stack = build(e);
                if (stack.isEmpty()) continue;
                charge(stack);
                String ammoKey = "";
                if ("gun".equals(e.type)) {
                    ResourceLocation ammoId = TaczCompat.ammoId(new ResourceLocation(e.id));
                    if (ammoId != null) {
                        ammoKey = "ammo/" + ammoId;
                        String k = ammoKey;
                        if (ammo.stream().noneMatch(o -> o.key().equals(k))) {
                            ItemStack a = TaczCompat.ammoStack(ammoId);
                            if (!a.isEmpty()) ammo.add(new Offer(k, "ammo", file.settings.taczAmmoPrice, a, file.settings.taczAmmoCount, ""));
                        }
                    }
                }
                String key = i + "/" + e.id;
                int price = e.price > 0 ? e.price : armorPrice(stack);
                out.put(key, new Offer(key, e.category, price, stack, Math.max(1, e.count), ammoKey));
            } catch (Exception ex) {
                System.err.println("[killshop] Пропущен товар " + e.id + ": " + ex.getMessage());
            }
        }
        ammo.forEach(o -> out.put(o.key(), o));
        for (ResourceLocation id : TaczCompat.attachments()) {
            if (id.getPath().contains("loudener")) continue;
            ItemStack s = TaczCompat.attachmentStack(id);
            if (!s.isEmpty()) out.put("att/" + id, new Offer("att/" + id, "attach", file.settings.attachmentPrice, s, 1, ""));
        }
        return out;
    }

    private static ItemStack build(Entry e) throws Exception {
        if ("gun".equals(e.type)) return TaczCompat.gunStack(new ResourceLocation(e.id));
        if ("vehicle".equals(e.type)) {
            if (EntityType.byString(e.id).isEmpty()) return ItemStack.EMPTY;
            ItemStack s = item("superbwarfare:container");
            if (s.isEmpty()) return s;
            CompoundTag data = new CompoundTag();
            data.putString("EntityType", e.id);
            data.putString("id", "superbwarfare:container");
            s.addTagElement("BlockEntityTag", data);
            return s;
        }
        for (String id : e.id.split("\\|")) {
            ItemStack s = item(id);
            if (!s.isEmpty()) {
                if (e.nbt != null && !e.nbt.isEmpty()) s.setTag(TagParser.parseTag(e.nbt));
                return s;
            }
        }
        return ItemStack.EMPTY;
    }

    /** Чем лучше броня, тем дороже. */
    private static int armorPrice(ItemStack stack) {
        Settings s = file.settings;
        if (!(stack.getItem() instanceof ArmorItem armor)) return 400;
        int d = armor.getDefense();
        return s.armorBasePrice + d * d * s.armorDefensePrice + Math.round(armor.getToughness() * s.armorToughnessPrice);
    }

    /** Аккумуляторы и всё, что хранит энергию, продаются заряженными. */
    private static void charge(ItemStack stack) {
        stack.getCapability(ForgeCapabilities.ENERGY).ifPresent(energy -> {
            for (int i = 0; i < 100_000 && energy.getEnergyStored() < energy.getMaxEnergyStored(); i++) {
                if (energy.receiveEnergy(energy.getMaxEnergyStored() - energy.getEnergyStored(), false) <= 0) break;
            }
        });
    }

    static ItemStack item(String id) {
        ResourceLocation rl = new ResourceLocation(id);
        return ForgeRegistries.ITEMS.containsKey(rl) ? new ItemStack(ForgeRegistries.ITEMS.getValue(rl)) : ItemStack.EMPTY;
    }
}
