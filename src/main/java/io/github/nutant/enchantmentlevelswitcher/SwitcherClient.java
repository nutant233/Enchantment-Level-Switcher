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
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.nutant.enchantmentlevelswitcher.api.SwitcherTypes.Row;

import java.util.*;

@EventBusSubscriber(modid = EditData.NS, value = Dist.CLIENT)
public final class SwitcherClient {

    static final KeyMapping.Category CATEGORY = new KeyMapping.Category(Identifier.fromNamespaceAndPath(EditData.NS, "switcher"));
    static final KeyMapping OPEN = new KeyMapping("key.enchantmentlevelswitcher.open", InputConstants.Type.KEYBOARD, InputConstants.KEY_G, CATEGORY);
    static boolean pending;

    @SubscribeEvent
    public static void register(RegisterKeyMappingsEvent e) {
        e.registerCategory(CATEGORY);
        e.register(OPEN);
        SwitcherMod.receiver = state -> {
            var mc = Minecraft.getInstance();
            if (!state.valid()) {
                pending = false;
                if (mc.gui.screen() instanceof SwitcherScreen s && s.state.token().equals(state.token())) mc.gui.setScreen(null);
                return;
            }
            if (mc.gui.screen() instanceof SwitcherScreen s && s.state.token().equals(state.token())) s.update(state);
            else if (pending && mc.gui.screen() == null) mc.gui.setScreen(new SwitcherScreen(state));
            pending = false;
        };
    }

    static Component name(Row row) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) return Component.translatable("screen.enchantmentlevelswitcher.unknown");
        var id = Identifier.tryParse(row.id());
        if (id == null) return Component.translatable("screen.enchantmentlevelswitcher.unknown");
        return mc.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(ResourceKey.create(Registries.ENCHANTMENT, id)).map(h -> h.value().description()).orElse(Component.translatable("screen.enchantmentlevelswitcher.unknown"));
    }

    @EventBusSubscriber(modid = EditData.NS, value = Dist.CLIENT)
    public static class Events {

        @SubscribeEvent
        public static void tick(ClientTickEvent.Post e) {
            var mc = Minecraft.getInstance();
            while (OPEN.consumeClick()) if (mc.player != null && mc.level != null && mc.gui.screen() == null && !EditData.rows(mc.player.getMainHandItem(), mc.level.registryAccess()).isEmpty()) {
                pending = true;
                ClientPacketDistributor.sendToServer(new SwitcherMod.Request(new UUID(0, 0), mc.player.getInventory().getSelectedSlot(), 0, "", -1));
            }
        }

        @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
        public static void tooltip(ItemTooltipEvent e) {
            var mc = Minecraft.getInstance();
            if (mc.level == null) return;
            var rows = EditData.rows(e.getItemStack(), mc.level.registryAccess()).stream().filter(r -> r.recorded() && r.level() != r.original()).toList();
            if (rows.isEmpty()) return;
            e.getToolTip().add(Component.translatable("tooltip.enchantmentlevelswitcher.modified"));
            for (var row : rows) e.getToolTip().add(Component.translatable(row.level() == 0 ? "tooltip.enchantmentlevelswitcher.deleted" : "tooltip.enchantmentlevelswitcher.entry", name(row), row.original(), row.level()).withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    }
}
