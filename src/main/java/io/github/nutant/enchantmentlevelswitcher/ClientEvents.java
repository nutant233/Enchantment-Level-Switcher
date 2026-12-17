package io.github.nutant.enchantmentlevelswitcher;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.ClientRegistry;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.nutant.enchantmentlevelswitcher.api.SwitcherTypes.Entry;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid = SwitcherMod.ID, value = Dist.CLIENT)
public final class ClientEvents {

    private static boolean pending;
    static final KeyMapping OPEN = new KeyMapping("key.enchantmentlevelswitcher.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, "key.categories.enchantmentlevelswitcher");

    @Mod.EventBusSubscriber(modid = SwitcherMod.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Keys {

        @SubscribeEvent
        public static void register(FMLClientSetupEvent event) {
            event.enqueueWork(() -> ClientRegistry.registerKeyBinding(OPEN));
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase == TickEvent.Phase.END) while (OPEN.consumeClick()) if (mc.player != null && mc.screen == null && !EnchantData.entries(mc.player.getMainHandItem()).isEmpty()) {
            pending = true;
            SwitcherNetwork.open();
        }
    }

    static void receive(SwitcherNetwork.State state) {
        Minecraft mc = Minecraft.getInstance();
        if (!state.accepted()) {
            pending = false;
            if (mc.screen instanceof SwitcherScreen s && s.token.equals(state.token())) mc.setScreen(null);
            if (mc.player != null) mc.player.displayClientMessage(new net.minecraft.network.chat.TranslatableComponent("message.enchantmentlevelswitcher.stale"), true);
            return;
        }
        if (mc.screen instanceof SwitcherScreen s && s.token.equals(state.token())) s.update(state.stack(), state.reasons());
        else if (pending && mc.screen == null) {
            pending = false;
            mc.setScreen(new SwitcherScreen(state.token(), state.stack(), state.reasons()));
        } else {
            pending = false;
            SwitcherNetwork.close(state.token());
        }
    }

    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.LOWEST)
    public static void tooltip(ItemTooltipEvent event) {
        for (Entry e : EnchantData.entries(event.getItemStack())) if (e.original() != null) {
            net.minecraft.resources.ResourceLocation id = net.minecraft.resources.ResourceLocation.tryParse(e.id());
            net.minecraft.world.item.enchantment.Enchantment enchantment = id == null ? null : net.minecraftforge.registries.ForgeRegistries.ENCHANTMENTS.getValue(id);
            Component name = enchantment == null ? new net.minecraft.network.chat.TranslatableComponent("enchantment.enchantmentlevelswitcher.unknown") : new net.minecraft.network.chat.TranslatableComponent(enchantment.getDescriptionId());
            Component line = e.level() == 0 ? new net.minecraft.network.chat.TranslatableComponent("tooltip.enchantmentlevelswitcher.deleted", name, e.original()) : new net.minecraft.network.chat.TranslatableComponent("tooltip.enchantmentlevelswitcher.changed", name, e.original(), e.level(), new net.minecraft.network.chat.TranslatableComponent("list.enchantmentlevelswitcher." + e.list()));
            event.getToolTip().add(line.copy().withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    }
}
