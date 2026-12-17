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
 ItemStack deleted=new ItemStack(Items.ENCHANTED_BOOK); m=new ItemEnchantments.Mutable(ItemEnchantments.EMPTY); m.set(holder,2); deleted.set(DataComponents.STORED_ENCHANTMENTS,m.toImmutable()); check(EditData.apply(deleted,access,1,"minecraft:sharpness",1),"book delete"); before=deleted.copy(); check(!EditData.apply(deleted,access,1,"minecraft:sharpness",1),"repeat delete"); check(!EditData.apply(deleted,access,1,"minecraft:sharpness",0),"lower deleted"); check(ItemStack.matches(before,deleted),"deleted no-op wrote"); check(!EditData.rows(deleted,access).isEmpty(),"fully deleted item cannot open"); check(EditData.apply(deleted,access,1,"minecraft:sharpness",2),"book restore");
 for(int malformed=0;malformed<5;malformed++) { CompoundTag corrupt=new CompoundTag(), ns=new CompoundTag(), entries=new CompoundTag(); if(malformed==0) corrupt.putString(EditData.JOURNAL,"keep"); else if(malformed==1) { ns.putString("enchantments","keep"); corrupt.put(EditData.JOURNAL,ns); } else { if(malformed==2) entries.putString("minecraft:sharpness","keep"); else entries.putInt("minecraft:sharpness",malformed==3?0:256); ns.put("enchantments",entries); corrupt.put(EditData.JOURNAL,ns); } edge.set(DataComponents.CUSTOM_DATA,CustomData.of(corrupt)); before=edge.copy(); for(int action=0;action<3;action++) check(!EditData.apply(edge,access,0,"minecraft:sharpness",action),"malformed accepted "+malformed); check(ItemStack.matches(before,edge),"malformed data changed"); }
 System.out.println("DATA TESTS PASSED: non-mutating reads, original preservation, delete/restore, partial restore, custom data preservation/cleanup, unknown IDs, separate components");
 }
}
