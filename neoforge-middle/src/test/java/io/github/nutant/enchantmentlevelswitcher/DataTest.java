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
 public static void main(String[] args) {
 net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(),java.util.List.of(),java.util.List.of(),java.util.List.of(),java.util.Map.of());
 SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); var access=VanillaRegistries.createLookup(); var holder=access.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS);
 ItemStack stack=new ItemStack(Items.DIAMOND_SWORD); var m=new ItemEnchantments.Mutable(ItemEnchantments.EMPTY); m.set(holder,5); stack.set(DataComponents.ENCHANTMENTS,m.toImmutable());
 CompoundTag other=new CompoundTag(); other.putString("other","preserve"); stack.set(DataComponents.CUSTOM_DATA,CustomData.of(other)); ItemStack before=stack.copy(); EditData.rows(stack,access); check(ItemStack.matches(before,stack),"read wrote data");
 check(EditData.apply(stack,access,0,"minecraft:sharpness",0),"decrease"); check(EditData.apply(stack,access,0,"minecraft:sharpness",0),"decrease twice"); check(EditData.rows(stack,access).getFirst().original()==5,"overwrote original");
 check(EditData.apply(stack,access,0,"minecraft:sharpness",2),"restore still present"); check(stack.get(DataComponents.CUSTOM_DATA).copyTag().equals(other),"custom data differs");
 check(EditData.apply(stack,access,0,"minecraft:sharpness",1),"delete"); check(EditData.rows(stack,access).getFirst().level()==0,"deleted row"); check(EditData.apply(stack,access,0,"minecraft:sharpness",2),"restore deleted");
 stack.remove(DataComponents.CUSTOM_DATA); EditData.apply(stack,access,0,"minecraft:sharpness",0); EditData.apply(stack,access,0,"minecraft:sharpness",2); check(!stack.has(DataComponents.CUSTOM_DATA),"empty custom data");
 CompoundTag data=new CompoundTag(), mod=new CompoundTag(), list=new CompoundTag(); list.putInt("missing:unknown",7); mod.put("enchantments",list); data.put(EditData.JOURNAL,mod); stack.set(DataComponents.CUSTOM_DATA,CustomData.of(data)); before=stack.copy(); check(!EditData.apply(stack,access,0,"missing:unknown",2),"unknown restored"); check(ItemStack.matches(before,stack),"unknown lost");
 m=new ItemEnchantments.Mutable(ItemEnchantments.EMPTY); m.set(holder,3); stack.set(DataComponents.STORED_ENCHANTMENTS,m.toImmutable()); EditData.apply(stack,access,1,"minecraft:sharpness",1); check(stack.get(DataComponents.ENCHANTMENTS).getLevel(holder)==5,"lists mixed"); EditData.apply(stack,access,1,"minecraft:sharpness",2); check(stack.get(DataComponents.STORED_ENCHANTMENTS).getLevel(holder)==3,"stored restore");
 stack.remove(DataComponents.CUSTOM_DATA);
  m=new ItemEnchantments.Mutable(ItemEnchantments.EMPTY); m.set(holder,1); stack.set(DataComponents.ENCHANTMENTS,m.toImmutable()); before=stack.copy(); check(!EditData.apply(stack,access,0,"minecraft:sharpness",0),"lowered level one"); check(ItemStack.matches(before,stack),"rejection wrote data");
  m.set(holder,5); var second=access.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.UNBREAKING); m.set(second,3); stack.set(DataComponents.ENCHANTMENTS,m.toImmutable()); check(EditData.apply(stack,access,0,"minecraft:sharpness",0),"first lower"); check(EditData.apply(stack,access,0,"minecraft:unbreaking",1),"second delete"); check(EditData.apply(stack,access,0,"minecraft:sharpness",2),"partial restore"); check(EditData.rows(stack,access).stream().anyMatch(r->r.id().equals("minecraft:unbreaking") && r.recorded() && r.original()==3),"partial restore lost other"); check(EditData.apply(stack,access,0,"minecraft:unbreaking",2),"second restore"); check(!stack.has(DataComponents.CUSTOM_DATA),"partial cleanup");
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
  for(Tag bad: java.util.List.of(StringTag.valueOf("invalid"),ShortTag.valueOf((short)5),IntTag.valueOf(0),IntTag.valueOf(256))) {
   CompoundTag broken=new CompoundTag(), ns=new CompoundTag(), originals=new CompoundTag(); originals.put("minecraft:sharpness",bad); ns.put("enchantments",originals); broken.put(EditData.JOURNAL,ns); stack.set(DataComponents.CUSTOM_DATA,CustomData.of(broken));
   for(int action=0;action<3;action++) { before=stack.copy(); check(!EditData.apply(stack,access,0,"minecraft:sharpness",action),"accepted malformed record"); check(ItemStack.matches(before,stack),"changed malformed record"); }
  }
  for(int shape=0;shape<2;shape++) { CompoundTag broken=new CompoundTag(), ns=new CompoundTag(); if(shape==0) broken.putString(EditData.JOURNAL,"invalid"); else { ns.putString("enchantments","invalid"); broken.put(EditData.JOURNAL,ns); } stack.set(DataComponents.CUSTOM_DATA,CustomData.of(broken)); before=stack.copy(); check(!EditData.apply(stack,access,0,"minecraft:sharpness",0),"accepted malformed namespace"); check(ItemStack.matches(before,stack),"changed malformed namespace"); }
  System.out.println("DATA TESTS PASSED: non-mutating reads, original preservation, delete/restore, partial restore, custom data preservation/cleanup, unknown IDs, separate components");
 }
}
