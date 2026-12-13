package com.killshop;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class Network {
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(KillShopMod.MODID, "main"), () -> "1", "1"::equals, "1"::equals);

    /** Клиент -> сервер. Пустой key = просто открыть магазин. */
    public record Request(String key) {}

    /** Сервер -> клиент. */
    public record State(long balance, int team, String message, List<Catalog.Offer> offers) {}

    public static void register() {
        CHANNEL.registerMessage(0, Request.class,
                (m, b) -> b.writeUtf(m.key()),
                b -> new Request(b.readUtf()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> {
                        ServerPlayer p = ctx.get().getSender();
                        if (p == null) return;
                        if (m.key().isEmpty()) sendShop(p, "");
                        else Shop.buy(p, m.key());
                    });
                    ctx.get().setPacketHandled(true);
                }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(1, State.class, Network::write, Network::read,
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                            () -> () -> com.killshop.client.ShopScreen.receive(m)));
                    ctx.get().setPacketHandled(true);
                }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    private static void write(State s, FriendlyByteBuf b) {
        b.writeLong(s.balance());
        b.writeVarInt(s.team());
        b.writeUtf(s.message());
        b.writeVarInt(s.offers().size());
        for (Catalog.Offer o : s.offers()) {
            b.writeUtf(o.key());
            b.writeUtf(o.category());
            b.writeVarInt(o.price());
            b.writeItem(o.stack());
            b.writeVarInt(o.count());
            b.writeUtf(o.ammoKey());
        }
    }

    private static State read(FriendlyByteBuf b) {
        long balance = b.readLong();
        int team = b.readVarInt();
        String message = b.readUtf();
        int n = b.readVarInt();
        List<Catalog.Offer> offers = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            String key = b.readUtf();
            String category = b.readUtf();
            int price = b.readVarInt();
            ItemStack stack = b.readItem();
            offers.add(new Catalog.Offer(key, category, price, stack, b.readVarInt(), b.readUtf()));
        }
        return new State(balance, team, message, offers);
    }

    public static void sendShop(ServerPlayer p, String message) {
        int team = Bridge.team(p.server, p.getUUID());
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new State(Wallet.get(p.server).balance(p.getUUID()),
                team, message, new ArrayList<>(Catalog.offers(team).values())));
    }

    public static void request(String key) {
        CHANNEL.sendToServer(new Request(key));
    }
}
