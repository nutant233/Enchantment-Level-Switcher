package io.github.nutant.enchantmentlevelswitcher.forge;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.nbt.*;
public final class CoreTest {
 static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
 public static void main(String[] args){
  // Standalone harness has no Forge launch scan; seed its empty loading state for Item component events.
  try {
   var list=net.minecraftforge.fml.loading.LoadingModList.of(java.util.List.of(),java.util.List.of(),null);
   list.setBrokenFiles(java.util.List.of());
   var layers=net.minecraftforge.fml.loading.FMLLoader.class.getDeclaredField("moduleLayerManager");
   layers.setAccessible(true);
   layers.set(null,java.lang.reflect.Proxy.newProxyInstance(CoreTest.class.getClassLoader(),new Class<?>[]{layers.getType()},
       (proxy,method,params)->java.util.Optional.of(ModuleLayer.boot())));
   var field=net.minecraftforge.fml.loading.FMLLoader.class.getDeclaredField("loadingModList");field.setAccessible(true);field.set(null,list);
   var dist=net.minecraftforge.fml.loading.FMLLoader.class.getDeclaredField("dist");dist.setAccessible(true);dist.set(null,net.minecraftforge.api.distmarker.Dist.DEDICATED_SERVER);
  }catch(ReflectiveOperationException e){throw new AssertionError(e);}
  SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
  ItemStack stack=new ItemStack(Items.DIAMOND_SWORD); var mutable=new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);mutable.set(Enchantments.SHARPNESS,5);stack.set(DataComponents.ENCHANTMENTS,mutable.toImmutable());
  CompoundTag other=new CompoundTag();other.putString("other","preserved");stack.set(DataComponents.CUSTOM_DATA,CustomData.of(other));ItemStack before=stack.copy();EnchantData.entries(stack);check(ItemStack.matches(before,stack),"read changed stack");
  check(EnchantData.apply(stack,"Enchantments","minecraft:sharpness",EnchantData.Action.LOWER),"lower");check(EnchantData.apply(stack,"Enchantments","minecraft:sharpness",EnchantData.Action.LOWER),"lower twice");check(EnchantData.entries(stack).getFirst().original()==5,"original overwritten");
  check(EnchantData.apply(stack,"Enchantments","minecraft:sharpness",EnchantData.Action.RESTORE),"restore current");check(stack.get(DataComponents.CUSTOM_DATA).copyTag().equals(other),"other custom data changed");
  check(EnchantData.apply(stack,"Enchantments","minecraft:sharpness",EnchantData.Action.DELETE),"delete");check(EnchantData.entries(stack).getFirst().level()==0,"deleted level");check(EnchantData.apply(stack,"Enchantments","minecraft:sharpness",EnchantData.Action.RESTORE),"restore deleted");
  mutable.set(Enchantments.SHARPNESS,3);stack.set(DataComponents.STORED_ENCHANTMENTS,mutable.toImmutable());check(EnchantData.apply(stack,"StoredEnchantments","minecraft:sharpness",EnchantData.Action.DELETE),"stored delete");check(stack.get(DataComponents.ENCHANTMENTS).getLevel(Enchantments.SHARPNESS)==5,"components mixed");check(EnchantData.apply(stack,"StoredEnchantments","minecraft:sharpness",EnchantData.Action.RESTORE),"stored restore");
  mutable.set(Enchantments.SHARPNESS,1);stack.set(DataComponents.ENCHANTMENTS,mutable.toImmutable());before=stack.copy();check(!EnchantData.apply(stack,"Enchantments","minecraft:sharpness",EnchantData.Action.LOWER),"lower one");check(ItemStack.matches(before,stack),"no-op wrote");
  CompoundTag custom=other.copy(),mod=new CompoundTag(),saved=new CompoundTag();saved.putInt("missing:unknown",7);mod.put("Enchantments",saved);custom.put(EnchantData.JOURNAL,mod);stack.set(DataComponents.CUSTOM_DATA,CustomData.of(custom));before=stack.copy();check(!EnchantData.apply(stack,"Enchantments","missing:unknown",EnchantData.Action.RESTORE),"unknown restored");check(ItemStack.matches(before,stack),"unknown lost");
  stack.remove(DataComponents.CUSTOM_DATA);check(EnchantData.apply(stack,"Enchantments","minecraft:sharpness",EnchantData.Action.DELETE),"delete final");check(EnchantData.apply(stack,"Enchantments","minecraft:sharpness",EnchantData.Action.RESTORE),"restore final");check(!stack.has(DataComponents.CUSTOM_DATA),"empty custom data remains");
  for(Tag bad:new Tag[]{StringTag.valueOf("bad"),IntTag.valueOf(0),IntTag.valueOf(256),ShortTag.valueOf((short)3),StringTag.valueOf("3")}){
   for(int shape=0;shape<3;shape++){
    ItemStack malformed=stack.copy();CompoundTag badRoot=new CompoundTag(),badMod=new CompoundTag(),badList=new CompoundTag();
    if(shape==0)badRoot.put(EnchantData.JOURNAL,bad);else if(shape==1){badMod.put("Enchantments",bad);badRoot.put(EnchantData.JOURNAL,badMod);}else{badList.put("minecraft:sharpness",bad);badMod.put("Enchantments",badList);badRoot.put(EnchantData.JOURNAL,badMod);}
    malformed.set(DataComponents.CUSTOM_DATA,CustomData.of(badRoot));var copy=malformed.copy();
    for(var action:EnchantData.Action.values()){check(!EnchantData.apply(malformed,"Enchantments","minecraft:sharpness",action),"malformed accepted "+shape+" "+bad);check(ItemStack.matches(copy,malformed),"malformed modified");}
   }
  }
  ItemStack conflict=new ItemStack(Items.DIAMOND_SWORD);
  var external=new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
  external.set(Enchantments.SHARPNESS,5);
  conflict.set(DataComponents.ENCHANTMENTS,external.toImmutable());
  check(EnchantData.apply(conflict,"Enchantments","minecraft:sharpness",EnchantData.Action.LOWER),"initial lower");
  for(int changed : new int[]{2,5,6,0}) {
   external.set(Enchantments.SHARPNESS,changed);
   conflict.set(DataComponents.ENCHANTMENTS,external.toImmutable());
   before=conflict.copy();
   for(var action:EnchantData.Action.values()) {
    check(!EnchantData.apply(conflict,"Enchantments","minecraft:sharpness",action),"accepted conflict");
    check(ItemStack.matches(before,conflict),"conflict wrote data");
   }
  }
  var registryAccess=net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY);
  var buffer=new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),registryAccess);
  ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer,stack);check(ItemStack.matches(stack,ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer)),"component network roundtrip");buffer.release();
  System.out.println("CoreTest passed: real components, immutable originals, decrease/delete/restore, separate components, unknown preservation, unrelated custom data, cleanup");
 }
}
