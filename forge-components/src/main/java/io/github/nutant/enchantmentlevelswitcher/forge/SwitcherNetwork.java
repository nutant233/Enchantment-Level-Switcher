package io.github.nutant.enchantmentlevelswitcher.forge;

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
import net.minecraftforge.network.SimpleChannel;
import java.util.*;

@Mod.EventBusSubscriber(modid=EnchantmentLevelSwitcher.ID)
public final class SwitcherNetwork {
    private static final SimpleChannel CHANNEL = ChannelBuilder.named(ResourceLocation.fromNamespaceAndPath(EnchantmentLevelSwitcher.ID,"main")).networkProtocolVersion(1).simpleChannel();
    private record Session(UUID token, int slot, ItemStack identity, ItemStack snapshot) {}
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    public record Open() {}
    public record Edit(UUID token, String list, String id, int action) {}
    public record State(UUID token, ItemStack stack, boolean accepted) {}
    public record Close(UUID token) {}
    public static void register() {
        CHANNEL.messageBuilder(Open.class,0,NetworkDirection.PLAY_TO_SERVER)
                .encoder((p,b)->{}).decoder(b->new Open()).consumerMainThread((p,c)->{
                    ServerPlayer player=c.getSender(); if(player==null)return;
                    ItemStack stack=player.getMainHandItem();
                    if(stack.isEmpty()||EnchantData.entries(stack).isEmpty())return;
                    Session session=new Session(UUID.randomUUID(),player.getInventory().selected,stack,stack.copy());
                    SESSIONS.put(player.getUUID(),session); send(player,new State(session.token,stack.copy(),true));
                }).add();
        CHANNEL.messageBuilder(Edit.class,1,NetworkDirection.PLAY_TO_SERVER)
                .encoder((p,b)->{b.writeUUID(p.token);b.writeUtf(p.list,32);b.writeUtf(p.id,256);b.writeVarInt(p.action);})
                .decoder(b->new Edit(b.readUUID(),b.readUtf(32),b.readUtf(256),b.readVarInt()))
                .consumerMainThread((p,c)->{
                    ServerPlayer player=c.getSender(); if(player==null)return;
                    Session session=SESSIONS.get(player.getUUID());
                    if(session==null||!session.token.equals(p.token))return;
                    ItemStack current=player.getMainHandItem();
                    if(player.getInventory().selected!=session.slot||current!=session.identity||!ItemStack.matches(current,session.snapshot)) {
                        SESSIONS.remove(player.getUUID()); send(player,new State(p.token,ItemStack.EMPTY,false));return;
                    }
                    if(p.action<0||p.action>=EnchantData.Action.values().length)return;
                    EnchantData.apply(current,p.list,p.id,EnchantData.Action.values()[p.action]);
                    SESSIONS.put(player.getUUID(),new Session(session.token,session.slot,current,current.copy()));
                    player.getInventory().setChanged();player.containerMenu.broadcastChanges();
                    send(player,new State(session.token,current.copy(),true));
                }).add();
        CHANNEL.messageBuilder(State.class,2,NetworkDirection.PLAY_TO_CLIENT)
                .encoder((p,b)->{b.writeUUID(p.token);ItemStack.OPTIONAL_STREAM_CODEC.encode(b,p.stack);b.writeBoolean(p.accepted);})
                .decoder(b->new State(b.readUUID(),ItemStack.OPTIONAL_STREAM_CODEC.decode(b),b.readBoolean()))
                .consumerMainThread((p,c)->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->ClientEvents.receive(p))).add();
        CHANNEL.messageBuilder(Close.class,3,NetworkDirection.PLAY_TO_SERVER)
                .encoder((p,b)->b.writeUUID(p.token)).decoder(b->new Close(b.readUUID()))
                .consumerMainThread((p,c)->{ServerPlayer player=c.getSender();if(player==null)return;
                    Session s=SESSIONS.get(player.getUUID());if(s!=null&&s.token.equals(p.token))SESSIONS.remove(player.getUUID());}).add();
        CHANNEL.build();
    }
    private static void send(ServerPlayer p,State s){CHANNEL.send(s,PacketDistributor.PLAYER.with(p));}
    public static void open(){CHANNEL.send(new Open(),PacketDistributor.SERVER.noArg());}
    public static void edit(UUID token,String list,String id,EnchantData.Action action){CHANNEL.send(new Edit(token,list,id,action.ordinal()),PacketDistributor.SERVER.noArg());}
    public static void close(UUID token){CHANNEL.send(new Close(token),PacketDistributor.SERVER.noArg());}
    @SubscribeEvent public static void tick(net.minecraftforge.event.TickEvent.PlayerTickEvent.Pre event) {
        if(!(event.player instanceof ServerPlayer player))return;
        Session s=SESSIONS.get(player.getUUID());if(s==null)return;
        ItemStack current=player.getMainHandItem();
        if(player.getInventory().selected!=s.slot||current!=s.identity||!ItemStack.matches(current,s.snapshot)) {
            SESSIONS.remove(player.getUUID());send(player,new State(s.token,ItemStack.EMPTY,false));
        }
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event){SESSIONS.remove(event.getEntity().getUUID());}
}
