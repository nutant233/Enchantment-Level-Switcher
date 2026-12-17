package io.github.nutant.enchantmentlevelswitcher.forge;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid=EnchantmentLevelSwitcher.ID,value=Dist.CLIENT)
public final class ClientEvents {
    static final KeyMapping OPEN=new KeyMapping("key.enchantmentlevelswitcher.open",InputConstants.Type.KEYSYM,GLFW.GLFW_KEY_G,"key.categories.enchantmentlevelswitcher");
    @Mod.EventBusSubscriber(modid=EnchantmentLevelSwitcher.ID,value=Dist.CLIENT,bus=Mod.EventBusSubscriber.Bus.MOD)
    public static final class Keys {
        @SubscribeEvent public static void register(RegisterKeyMappingsEvent event){event.register(OPEN);}
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent.Post event){
        Minecraft mc=Minecraft.getInstance();
        while(OPEN.consumeClick())if(mc.player!=null&&mc.screen==null&&!mc.player.getMainHandItem().isEmpty()&&!EnchantData.entries(mc.player.getMainHandItem()).isEmpty())SwitcherNetwork.open();
    }
    static void receive(SwitcherNetwork.State state){
        Minecraft mc=Minecraft.getInstance();
        if(!state.accepted()){
            if(mc.screen instanceof SwitcherScreen s&&s.token.equals(state.token()))mc.setScreen(null);
            if(mc.player!=null)mc.player.displayClientMessage(Component.translatable("message.enchantmentlevelswitcher.stale"),true);
            return;
        }
        if(mc.screen instanceof SwitcherScreen s&&s.token.equals(state.token()))s.update(state.stack());
        else mc.setScreen(new SwitcherScreen(state.token(),state.stack()));
    }
    static Component name(EnchantData.Entry e){
        var id=net.minecraft.resources.ResourceLocation.tryParse(e.id());
        var enchantment=id==null?null:net.minecraft.core.registries.BuiltInRegistries.ENCHANTMENT.get(id);
        return enchantment==null?Component.translatable("screen.enchantmentlevelswitcher.unknown"):Component.translatable(enchantment.getDescriptionId());
    }
    @SubscribeEvent(priority=net.minecraftforge.eventbus.api.EventPriority.LOWEST) public static void tooltip(ItemTooltipEvent event){
        for(EnchantData.Entry e:EnchantData.entries(event.getItemStack()))if(e.original()!=null){
            event.getToolTip().add((e.level()==0?Component.translatable("tooltip.enchantmentlevelswitcher.deleted",name(e),e.original()):Component.translatable("tooltip.enchantmentlevelswitcher.changed",name(e),e.original(),e.level(),Component.translatable("list.enchantmentlevelswitcher."+e.list()))).withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    }
}
