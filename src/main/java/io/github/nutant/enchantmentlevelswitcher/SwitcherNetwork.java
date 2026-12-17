package io.github.nutant.enchantmentlevelswitcher;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.*;
import net.minecraftforge.network.simple.SimpleChannel;

import io.github.nutant.enchantmentlevelswitcher.api.SwitcherTypes.Action;
import io.github.nutant.enchantmentlevelswitcher.api.SwitcherTypes.Entry;

import java.util.*;

@Mod.EventBusSubscriber(modid = SwitcherMod.ID)
public final class SwitcherNetwork {

    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(SwitcherMod.ID, "main"), () -> "2", "2"::equals, "2"::equals);

    private record Session(UUID token, int slot, ItemStack identity, ItemStack snapshot) {}

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    public record Open() {}

    public record Edit(UUID token, String list, String id, int action) {}

    public record State(UUID token, ItemStack stack, boolean accepted, Map<String, Integer> reasons) {

        public State(UUID token, ItemStack stack, boolean accepted) {
            this(token, stack, accepted, snapshotReasons(stack));
        }
    }

    private static Map<String, Integer> snapshotReasons(ItemStack stack) {
        Map<String, Integer> reasons = new HashMap<>();
        for (Entry entry : EnchantData.entries(stack)) reasons.put(entry.id(), SwitcherPolicy.reason(entry.id()));
        return reasons;
    }

    public record Close(UUID token) {}

    public static void register() {
        CHANNEL.messageBuilder(Open.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder((p, b) -> {}).decoder(b -> new Open()).consumer(onMainThread((p, c) -> {
                    ServerPlayer player = c.get().getSender();
                    if (player == null) return;
                    ItemStack stack = player.getMainHandItem();
                    if (stack.isEmpty() || EnchantData.entries(stack).isEmpty()) {
                        send(player, new State(UUID.randomUUID(), ItemStack.EMPTY, false));
                        return;
                    }
                    Session session = new Session(UUID.randomUUID(), player.getInventory().selected, stack, stack.copy());
                    SESSIONS.put(player.getUUID(), session);
                    send(player, new State(session.token, stack.copy(), true));
                })).add();
        CHANNEL.messageBuilder(Edit.class, 1, NetworkDirection.PLAY_TO_SERVER)
                .encoder((p, b) -> {
                    b.writeUUID(p.token);
                    b.writeUtf(p.list, 32);
                    b.writeUtf(p.id, 256);
                    b.writeVarInt(p.action);
                })
                .decoder(b -> new Edit(b.readUUID(), b.readUtf(32), b.readUtf(256), b.readVarInt()))
                .consumer(onMainThread((p, c) -> {
                    ServerPlayer player = c.get().getSender();
                    if (player == null) return;
                    Session session = SESSIONS.get(player.getUUID());
                    if (session == null || !session.token.equals(p.token)) return;
                    ItemStack current = player.getMainHandItem();
                    if (player.getInventory().selected != session.slot || current != session.identity || !ItemStack.matches(current, session.snapshot)) {
                        SESSIONS.remove(player.getUUID());
                        send(player, new State(p.token, ItemStack.EMPTY, false));
                        return;
                    }
                    if (p.action < 0 || p.action >= Action.values().length) return;
                    EnchantData.apply(current, p.list, p.id, Action.values()[p.action]);
                    SESSIONS.put(player.getUUID(), new Session(session.token, session.slot, current, current.copy()));
                    player.getInventory().setChanged();
                    player.containerMenu.broadcastChanges();
                    send(player, new State(session.token, current.copy(), true));
                })).add();
        CHANNEL.messageBuilder(State.class, 2, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((p, b) -> {
                    b.writeUUID(p.token);
                    b.writeItem(p.stack);
                    b.writeBoolean(p.accepted);
                    b.writeMap(p.reasons, (buf, id) -> buf.writeUtf(id, 256), (buf, reason) -> buf.writeVarInt(reason));
                })
                .decoder(b -> new State(b.readUUID(), b.readItem(), b.readBoolean(), b.readMap(buf -> buf.readUtf(256), FriendlyByteBuf::readVarInt)))
                .consumer(onMainThread((p, c) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientEvents.receive(p)))).add();
        CHANNEL.messageBuilder(Close.class, 3, NetworkDirection.PLAY_TO_SERVER)
                .encoder((p, b) -> b.writeUUID(p.token)).decoder(b -> new Close(b.readUUID()))
                .consumer(onMainThread((p, c) -> {
                    ServerPlayer player = c.get().getSender();
                    if (player == null) return;
                    Session s = SESSIONS.get(player.getUUID());
                    if (s != null && s.token.equals(p.token)) SESSIONS.remove(player.getUUID());
                })).add();
    }

    private static <T> java.util.function.BiConsumer<T, java.util.function.Supplier<net.minecraftforge.network.NetworkEvent.Context>> onMainThread(java.util.function.BiConsumer<T, java.util.function.Supplier<net.minecraftforge.network.NetworkEvent.Context>> handler) {
        return (packet, context) -> {
            context.get().enqueueWork(() -> handler.accept(packet, context));
            context.get().setPacketHandled(true);
        };
    }

    private static void send(ServerPlayer p, State s) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), s);
    }

    public static void open() {
        CHANNEL.sendToServer(new Open());
    }

    public static void edit(UUID token, String list, String id, Action action) {
        CHANNEL.sendToServer(new Edit(token, list, id, action.ordinal()));
    }

    public static void close(UUID token) {
        CHANNEL.sendToServer(new Close(token));
    }

    @SubscribeEvent
    public static void tick(net.minecraftforge.event.TickEvent.PlayerTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.START || !(event.player instanceof ServerPlayer player)) return;
        Session s = SESSIONS.get(player.getUUID());
        if (s == null) return;
        ItemStack current = player.getMainHandItem();
        if (player.getInventory().selected != s.slot || current != s.identity || !ItemStack.matches(current, s.snapshot)) {
            SESSIONS.remove(player.getUUID());
            send(player, new State(s.token, ItemStack.EMPTY, false));
        }
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        SESSIONS.remove(event.getEntity().getUUID());
    }
}
