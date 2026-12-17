package io.github.nutant.enchantmentlevelswitcher;

import net.minecraft.client.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.nutant.enchantmentlevelswitcher.api.SwitcherTypes.Row;
import org.lwjgl.glfw.GLFW;

import java.util.*;

@EventBusSubscriber(modid = EditData.NS, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class SwitcherClient {

    static final KeyMapping OPEN = new KeyMapping("key.enchantmentlevelswitcher.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, "key.categories.enchantmentlevelswitcher");
    static boolean pending;

    @SubscribeEvent
    public static void register(RegisterKeyMappingsEvent e) {
        e.register(OPEN);
        SwitcherMod.receiver = state -> {
            var mc = Minecraft.getInstance();
            if (!state.valid()) {
                pending = false;
                if (mc.screen instanceof SwitcherScreen s && s.state.token().equals(state.token())) mc.setScreen(null);
                return;
            }
            if (mc.screen instanceof SwitcherScreen s && s.state.token().equals(state.token())) s.update(state);
            else if (pending && mc.screen == null) mc.setScreen(new SwitcherScreen(state));
            pending = false;
        };
    }

    static Component name(Row row) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) return Component.translatable("screen.enchantmentlevelswitcher.unknown_name");
        var id = ResourceLocation.tryParse(row.id());
        if (id == null) return Component.translatable("screen.enchantmentlevelswitcher.unknown_name");
        return mc.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(ResourceKey.create(Registries.ENCHANTMENT, id)).map(h -> h.value().description()).orElse(Component.translatable("screen.enchantmentlevelswitcher.unknown_name"));
    }

    @EventBusSubscriber(modid = EditData.NS, value = Dist.CLIENT)
    public static class Events {

        @SubscribeEvent
        public static void tick(ClientTickEvent.Post e) {
            var mc = Minecraft.getInstance();
            while (OPEN.consumeClick()) if (mc.player != null && mc.level != null && mc.screen == null && !EditData.rows(mc.player.getMainHandItem(), mc.level.registryAccess()).isEmpty()) {
                pending = true;
                PacketDistributor.sendToServer(new SwitcherMod.Request(new UUID(0, 0), mc.player.getInventory().selected, 0, "", -1));
            }
        }

        @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
        public static void tooltip(ItemTooltipEvent e) {
            var mc = Minecraft.getInstance();
            if (mc.level == null) return;
            var rows = EditData.rows(e.getItemStack(), mc.level.registryAccess()).stream().filter(r -> r.recorded() && r.level() != r.original()).toList();
            if (rows.isEmpty()) return;
            for (var row : rows) e.getToolTip().add((row.level() == 0 ? Component.translatable("tooltip.enchantmentlevelswitcher.deleted", name(row), row.original()) : Component.translatable("tooltip.enchantmentlevelswitcher.entry", name(row), row.original(), row.level())).withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    }
}
