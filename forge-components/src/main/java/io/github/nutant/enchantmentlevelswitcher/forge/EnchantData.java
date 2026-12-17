package io.github.nutant.enchantmentlevelswitcher.forge;

import net.minecraft.core.component.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.*;
import java.util.*;

/** Only vanilla data components hold enchantments; custom_data stores the original-level journal. */
public final class EnchantData {
 public static final String JOURNAL="enchantmentlevelswitcher";
 public static final List<String> LISTS=List.of("Enchantments","StoredEnchantments");
 public enum Action { LOWER, DELETE, RESTORE }
 public record Entry(String list,String id,int level,Integer original) {}
 public static DataComponentType<ItemEnchantments> type(String list) { return list.equals(LISTS.get(0))?DataComponents.ENCHANTMENTS:DataComponents.STORED_ENCHANTMENTS; }
 public static boolean registered(String id) { ResourceLocation key=ResourceLocation.tryParse(id); return key!=null && BuiltInRegistries.ENCHANTMENT.containsKey(key); }
 static CompoundTag root(ItemStack stack) { return stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag(); }
 public static List<Entry> entries(ItemStack stack) {
  List<Entry> result=new ArrayList<>(); CompoundTag mod=root(stack).getCompound(JOURNAL);
  for(String list:LISTS) {
   Map<String,Integer> current=new TreeMap<>();
   for(var e:stack.getOrDefault(type(list),ItemEnchantments.EMPTY).entrySet()) current.put(BuiltInRegistries.ENCHANTMENT.getKey(e.getKey().value()).toString(),e.getIntValue());
   CompoundTag originals=mod.getCompound(list); Set<String> ids=new TreeSet<>(current.keySet()); ids.addAll(originals.getAllKeys());
   for(String id:ids) result.add(new Entry(list,id,current.getOrDefault(id,0),originals.contains(id,Tag.TAG_INT)?originals.getInt(id):null));
  }
  return result;
 }
 public static boolean apply(ItemStack stack,String list,String id,Action action) {
  if(!LISTS.contains(list)||id.length()>256||!registered(id))return false;
  CompoundTag custom=root(stack);
  if(custom.contains(JOURNAL) && !(custom.get(JOURNAL) instanceof CompoundTag)) return false;
  CompoundTag mod=custom.getCompound(JOURNAL);
  String bucket=list;
  if(mod.contains(bucket) && !(mod.get(bucket) instanceof CompoundTag)) return false;
  if(mod.contains("Expected") && !(mod.get("Expected") instanceof CompoundTag)) return false;
  CompoundTag originals=mod.getCompound(bucket);
  CompoundTag expected=mod.getCompound("Expected");
  if(expected.contains(bucket) && !(expected.get(bucket) instanceof CompoundTag)) return false;
  CompoundTag levels=expected.getCompound(bucket);
  Entry row=entries(stack).stream().filter(e->e.list.equals(list)&&e.id.equals(id)).findFirst().orElse(null);
  if(row==null) return false;
  boolean recorded=originals.contains(id);
  if(recorded && !(originals.get(id) instanceof IntTag)) return false;
  if(levels.contains(id) && !(levels.get(id) instanceof IntTag)) return false;
  Integer expectedLevel=levels.contains(id)?levels.getInt(id):null;
  if(!LevelGuard.matches(row.original,expectedLevel,row.level)) return false;
  boolean restore=action==Action.RESTORE;
  boolean lower=action==Action.LOWER;
  if(restore ? !recorded : row.level<=(lower ? 1 : 0) || row.level>255) return false;
  int target=restore ? row.original : lower ? row.level-1 : 0;
  if(restore) {
   originals.remove(id);
   levels.remove(id);
  } else {
   if(!recorded) originals.putInt(id,row.level);
   levels.putInt(id,target);
  }
  if(levels.isEmpty()) expected.remove(bucket); else expected.put(bucket,levels);
  if(expected.isEmpty()) mod.remove("Expected"); else mod.put("Expected",expected);
  if(originals.isEmpty()) mod.remove(bucket); else mod.put(bucket,originals);
  if(mod.isEmpty()) custom.remove(JOURNAL); else custom.put(JOURNAL,mod);
  ItemEnchantments.Mutable mutable=new ItemEnchantments.Mutable(stack.getOrDefault(type(list),ItemEnchantments.EMPTY));
  mutable.set(BuiltInRegistries.ENCHANTMENT.get(ResourceLocation.tryParse(id)),target);
  stack.set(type(list),mutable.toImmutable());
  if(custom.isEmpty())stack.remove(DataComponents.CUSTOM_DATA);else stack.set(DataComponents.CUSTOM_DATA,CustomData.of(custom));
  return true;
 }
}
