package com.killshop;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.*;

/** Пушки из паков TaCZ (maxstuff). Через отражение, чтобы не подключать TaCZ при сборке. */
public final class TaczCompat {
    private static Object gunData(ResourceLocation gunId) {
        try {
            Class<?> api = Class.forName("com.tacz.guns.api.TimelessAPI");
            Optional<?> index = (Optional<?>) api.getMethod("getCommonGunIndex", ResourceLocation.class).invoke(null, gunId);
            if (index.isEmpty()) return null;
            return index.get().getClass().getMethod("getGunData").invoke(index.get());
        } catch (Exception e) {
            return null;
        }
    }

    public static ResourceLocation ammoId(ResourceLocation gunId) {
        Object data = gunData(gunId);
        if (data == null) return null;
        try {
            return (ResourceLocation) data.getClass().getMethod("getAmmoId").invoke(data);
        } catch (Exception e) {
            return null;
        }
    }

    public static ItemStack gunStack(ResourceLocation gunId) {
        Object data = gunData(gunId);
        ItemStack stack = Catalog.item("tacz:modern_kinetic_gun");
        if (data == null || stack.isEmpty()) return ItemStack.EMPTY;
        CompoundTag tag = stack.getOrCreateTag();
        tag.putString("GunId", gunId.toString());
        try {
            List<?> modes = (List<?>) data.getClass().getMethod("getFireModeSet").invoke(data);
            if (!modes.isEmpty()) tag.putString("GunFireMode", ((Enum<?>) modes.get(0)).name());
        } catch (Exception e) {
            tag.putString("GunFireMode", "SEMI");
        }
        tag.putInt("GunCurrentAmmoCount", 0);
        return stack;
    }

    /** Все обвесы из всех установленных паков TaCZ. */
    public static List<ResourceLocation> attachments() {
        List<ResourceLocation> ids = new ArrayList<>();
        try {
            Class<?> api = Class.forName("com.tacz.guns.api.TimelessAPI");
            for (Object o : (Set<?>) api.getMethod("getAllCommonAttachmentIndex").invoke(null)) {
                ids.add((ResourceLocation) ((Map.Entry<?, ?>) o).getKey());
            }
        } catch (Exception e) {
            return List.of();
        }
        ids.sort(Comparator.comparing(ResourceLocation::toString));
        return ids;
    }

    public static ItemStack attachmentStack(ResourceLocation id) {
        ItemStack stack = Catalog.item("tacz:attachment");
        if (!stack.isEmpty()) stack.getOrCreateTag().putString("AttachmentId", id.toString());
        return stack;
    }

    public static ItemStack ammoStack(ResourceLocation ammoId) {
        ItemStack stack = Catalog.item("tacz:ammo");
        if (!stack.isEmpty()) stack.getOrCreateTag().putString("AmmoId", ammoId.toString());
        return stack;
    }
}
