package io.github.nutant.enchantmentlevelswitcher;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.nbt.*;
public class DataTest {
 static void check(boolean value,String message) { if(!value) throw new AssertionError(message); }
 public static void main(String[] args) throws Exception {
  // Standalone data harness: establish the environment queried by patched Minecraft static initialization.
  var loaderClass=net.neoforged.fml.loading.FMLLoader.class; var ctor=loaderClass.getDeclaredConstructor(ClassLoader.class,String[].class,net.neoforged.api.distmarker.Dist.class,boolean.class,java.nio.file.Path.class); ctor.setAccessible(true); var loader=ctor.newInstance(DataTest.class.getClassLoader(),new String[0],net.neoforged.api.distmarker.Dist.DEDICATED_SERVER,true,java.nio.file.Path.of("."));
 var loadingList=net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(),java.util.List.of(),java.util.List.of(),java.util.List.of(),java.util.List.of(),java.util.Map.of()); var loadingField=loaderClass.getDeclaredField("loadingModList"); loadingField.setAccessible(true); loadingField.set(loader,loadingList);
 SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); var access=VanillaRegistries.createWorldLookup(); net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(access).forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply); var holder=access.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS);
 ItemStack stack=new ItemStack(Items.DIAMOND_SWORD); var m=new ItemEnchantments.Mutable(ItemEnchantments.EMPTY); m.set(holder,5); stack.set(DataComponents.ENCHANTMENTS,m.toImmutable());
 CompoundTag other=new CompoundTag(); other.putString("other","preserve"); stack.set(DataComponents.CUSTOM_DATA,CustomData.of(other)); ItemStack before=stack.copy(); EditData.rows(stack,access); check(ItemStack.matches(before,stack),"read wrote data");
 check(EditData.apply(stack,access,0,"minecraft:sharpness",0),"decrease"); check(EditData.apply(stack,access,0,"minecraft:sharpness",0),"decrease twice"); check(EditData.rows(stack,access).getFirst().original()==5,"overwrote original");
 check(EditData.apply(stack,access,0,"minecraft:sharpness",2),"restore still present"); check(stack.get(DataComponents.CUSTOM_DATA).copyTag().equals(other),"custom data differs");
 check(EditData.apply(stack,access,0,"minecraft:sharpness",1),"delete"); check(EditData.rows(stack,access).getFirst().level()==0,"deleted row"); check(EditData.apply(stack,access,0,"minecraft:sharpness",2),"restore deleted");
 stack.remove(DataComponents.CUSTOM_DATA); EditData.apply(stack,access,0,"minecraft:sharpness",0); EditData.apply(stack,access,0,"minecraft:sharpness",2); check(!stack.has(DataComponents.CUSTOM_DATA),"empty custom data");
 CompoundTag data=new CompoundTag(), mod=new CompoundTag(), list=new CompoundTag(); list.putInt("missing:unknown",7); mod.put("enchantments",list); data.put(EditData.JOURNAL,mod); stack.set(DataComponents.CUSTOM_DATA,CustomData.of(data)); before=stack.copy(); check(!EditData.apply(stack,access,0,"missing:unknown",2),"unknown restored"); check(ItemStack.matches(before,stack),"unknown lost");
 m=new ItemEnchantments.Mutable(ItemEnchantments.EMPTY); m.set(holder,3); stack.set(DataComponents.STORED_ENCHANTMENTS,m.toImmutable()); EditData.apply(stack,access,1,"minecraft:sharpness",1); check(stack.get(DataComponents.ENCHANTMENTS).getLevel(holder)==5,"lists mixed"); EditData.apply(stack,access,1,"minecraft:sharpness",2); check(stack.get(DataComponents.STORED_ENCHANTMENTS).getLevel(holder)==3,"stored restore");
  ItemStack conflict=new ItemStack(Items.DIAMOND_SWORD);
  var external=new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
  external.set(holder,5);
  conflict.set(DataComponents.ENCHANTMENTS,external.toImmutable());
  check(EditData.apply(conflict,access,0,"minecraft:sharpness",0),"initial lower");
  for(int changed : new int[]{2,5,6,0}) {
   external.set(holder,changed);
   conflict.set(DataComponents.ENCHANTMENTS,external.toImmutable());
   before=conflict.copy();
   for(int action=0;action<3;action++) {
    check(!EditData.apply(conflict,access,0,"minecraft:sharpness",action),"accepted conflict");
    check(ItemStack.matches(before,conflict),"conflict wrote data");
   }
  }
 ItemStack edge=new ItemStack(Items.DIAMOND_SWORD); m=new ItemEnchantments.Mutable(ItemEnchantments.EMPTY); m.set(holder,1); edge.set(DataComponents.ENCHANTMENTS,m.toImmutable()); before=edge.copy(); check(!EditData.apply(edge,access,0,"minecraft:sharpness",0),"lower one must not delete"); check(!EditData.apply(edge,access,0,"minecraft:sharpness",2),"restore absent record"); check(ItemStack.matches(before,edge),"no-op wrote");
 CompoundTag bad=new CompoundTag(); bad.putString(EditData.JOURNAL,"retain"); edge.set(DataComponents.CUSTOM_DATA,CustomData.of(bad)); before=edge.copy(); check(!EditData.apply(edge,access,0,"minecraft:sharpness",1),"malformed namespace accepted"); check(ItemStack.matches(before,edge),"malformed namespace changed");
  bad=new CompoundTag(); CompoundTag badMod=new CompoundTag(); badMod.putString("enchantments","retain"); bad.put(EditData.JOURNAL,badMod); edge.set(DataComponents.CUSTOM_DATA,CustomData.of(bad)); before=edge.copy(); check(!EditData.apply(edge,access,0,"minecraft:sharpness",0),"malformed list accepted"); check(ItemStack.matches(before,edge),"malformed list changed");
  CompoundTag badList=new CompoundTag(); badList.putString("minecraft:sharpness","retain"); badMod.put("enchantments",badList); bad.put(EditData.JOURNAL,badMod); edge.set(DataComponents.CUSTOM_DATA,CustomData.of(bad)); before=edge.copy(); check(!EditData.apply(edge,access,0,"minecraft:sharpness",2),"malformed level accepted"); check(ItemStack.matches(before,edge),"malformed level changed");
  System.out.println("DATA TESTS PASSED: non-mutating reads, original preservation, delete/restore, partial restore, custom data preservation/cleanup, unknown IDs, separate components");
 }
}
