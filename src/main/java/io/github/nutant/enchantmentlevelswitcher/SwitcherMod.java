package io.github.nutant.enchantmentlevelswitcher;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import io.github.nutant.enchantmentlevelswitcher.api.SwitcherTypes.Reason;

import java.util.*;
import java.util.function.Consumer;

@Mod(EditData.NS)
public final class SwitcherMod {

    public static Consumer<State> receiver = state -> {};

    private record Session(UUID token, int slot, ItemStack identity, ItemStack snapshot) {}

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    private static void tick(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Session s = SESSIONS.get(player.getUUID());
        if (s == null) return;
        ItemStack held = player.getMainHandItem();
        if (player.getInventory().selected != s.slot || held != s.identity || !ItemStack.matches(held, s.snapshot)) {
            SESSIONS.remove(player.getUUID());
            PacketDistributor.sendToPlayer(player, new State(s.token, s.slot, ItemStack.EMPTY, false));
        }
    }

    public SwitcherMod(IEventBus bus, net.neoforged.fml.ModContainer container) {
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.SERVER, SwitcherPolicy.SPEC, "enchantmentlevelswitcher-server.toml");
        bus.addListener(this::register);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> SESSIONS.remove(e.getEntity().getUUID()));
        NeoForge.EVENT_BUS.addListener(SwitcherMod::tick);
    }

    public record Request(UUID token, int slot, int list, String id, int action) implements CustomPacketPayload {

        public static final Type<Request> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(EditData.NS, "request"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Request> CODEC = StreamCodec.of((b, p) -> {
            b.writeUUID(p.token);
            b.writeVarInt(p.slot);
            b.writeVarInt(p.list);
            b.writeUtf(p.id, 256);
            b.writeVarInt(p.action);
        }, b -> new Request(b.readUUID(), b.readVarInt(), b.readVarInt(), b.readUtf(256), b.readVarInt()));

        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record State(UUID token, int slot, ItemStack stack, boolean valid, Map<String, Reason> permissions) implements CustomPacketPayload {

        public State(UUID token, int slot, ItemStack stack, boolean valid) {
            this(token, slot, stack, valid, Map.of());
        }

        public static final Type<State> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(EditData.NS, "state"));
        public static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = StreamCodec.of((b, p) -> {
            b.writeUUID(p.token);
            b.writeVarInt(p.slot);
            ItemStack.OPTIONAL_STREAM_CODEC.encode(b, p.stack);
            b.writeBoolean(p.valid);
            b.writeVarInt(p.permissions.size());
            p.permissions.forEach((id, reason) -> {
                b.writeUtf(id, 256);
                b.writeEnum(reason);
            });
        }, b -> {
            UUID token = b.readUUID();
            int slot = b.readVarInt();
            ItemStack stack = ItemStack.OPTIONAL_STREAM_CODEC.decode(b);
            boolean valid = b.readBoolean();
            int size = b.readVarInt();
            if (size < 0 || size > 4096) throw new IllegalArgumentException("Invalid permission count");
            Map<String, Reason> permissions = new HashMap<>();
            for (int i = 0; i < size; i++) permissions.put(b.readUtf(256), b.readEnum(Reason.class));
            return new State(token, slot, stack, valid, Map.copyOf(permissions));
        });

        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    private void register(RegisterPayloadHandlersEvent e) {
        var registrar = e.registrar("2");
        registrar.playToServer(Request.TYPE, Request.CODEC, (p, c) -> c.enqueueWork(() -> handle((ServerPlayer) c.player(), p)));
        registrar.playToClient(State.TYPE, State.CODEC, (p, c) -> c.enqueueWork(() -> receiver.accept(p)));
    }

    private static void handle(ServerPlayer player, Request request) {
        int slot = player.getInventory().selected;
        ItemStack stack = player.getMainHandItem();
        if (request.action == -1) {
            SESSIONS.remove(player.getUUID());
            if (request.slot != slot || stack.isEmpty() || EditData.rows(stack, player.registryAccess()).isEmpty()) {
                PacketDistributor.sendToPlayer(player, new State(new UUID(0, 0), slot, ItemStack.EMPTY, false));
                return;
            }
            Session session = new Session(UUID.randomUUID(), slot, stack, stack.copy());
            SESSIONS.put(player.getUUID(), session);
            send(player, session, true);
            return;
        }
        Session session = SESSIONS.get(player.getUUID());
        if (session == null || !session.token.equals(request.token)) return;
        if (request.action == 3) {
            SESSIONS.remove(player.getUUID());
            return;
        }
        if (slot != session.slot || request.slot != session.slot || stack != session.identity || !ItemStack.matches(stack, session.snapshot)) {
            SESSIONS.remove(player.getUUID());
            PacketDistributor.sendToPlayer(player, new State(session.token, slot, ItemStack.EMPTY, false));
            return;
        }
        if (EditData.apply(stack, player.registryAccess(), request.list, request.id, request.action)) {
            session = new Session(session.token, slot, stack, stack.copy());
            SESSIONS.put(player.getUUID(), session);
            player.getInventory().setChanged();
            player.inventoryMenu.broadcastChanges();
            player.containerMenu.broadcastChanges();
        }
        send(player, session, true);
    }

    private static Map<String, Reason> permissions(ServerPlayer player, ItemStack stack) {
        Map<String, Reason> result = new HashMap<>();
        for (var row : EditData.rows(stack, player.registryAccess())) result.put(row.id(), SwitcherPolicy.reason(player.registryAccess(), row.id()));
        return Map.copyOf(result);
    }

    private static void send(ServerPlayer player, Session session, boolean valid) {
        PacketDistributor.sendToPlayer(player, new State(session.token, session.slot, session.snapshot.copy(), valid, permissions(player, session.snapshot)));
    }
}
