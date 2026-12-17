package io.github.nutant.enchantmentlevelswitcher;

import java.util.*;
import net.minecraft.core.Holder;
import net.minecraft.core.component.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.*;
import net.minecraft.core.HolderLookup;

/** All reads are non-mutating. Original levels are indexed by component and registry ID. */
public final class EditData {
 public static final String NS = "enchantmentlevelswitcher";
    public static final String JOURNAL = "enchantmentlevelswitcher";
 public record Row(int list, String id, int level, int original, boolean known, boolean recorded) {}
 public static DataComponentType<ItemEnchantments> type(int list) { return list == 0 ? DataComponents.ENCHANTMENTS : DataComponents.STORED_ENCHANTMENTS; }
 static String key(int list) { return list == 0 ? "enchantments" : "stored_enchantments"; }
 static CompoundTag root(ItemStack stack) { return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag(); }
 public static List<Row> rows(ItemStack stack, HolderLookup.Provider access) {
  List<Row> result = new ArrayList<>(); CompoundTag saved = root(stack).getCompound(JOURNAL).orElseGet(CompoundTag::new);
  var registry = access.lookupOrThrow(Registries.ENCHANTMENT);
  for (int list=0; list<2; list++) {
   Map<String,Integer> current = new TreeMap<>();
   for (var e : stack.getOrDefault(type(list), ItemEnchantments.EMPTY).entrySet()) e.getKey().unwrapKey().ifPresent(k -> current.put(k.location().toString(), e.getIntValue()));
   CompoundTag originals = saved.getCompound(key(list)).orElseGet(CompoundTag::new); Set<String> ids = new TreeSet<>(current.keySet()); ids.addAll(originals.keySet());
   for (String id : ids) { var location = ResourceLocation.tryParse(id); boolean known = location != null && registry.get(net.minecraft.resources.ResourceKey.create(Registries.ENCHANTMENT, location)).isPresent(); int level = current.getOrDefault(id,0); result.add(new Row(list,id,level,originals.getInt(id).orElse(level),known,originals.getInt(id).isPresent())); }
  }
  return result;
 }
 public static boolean apply(ItemStack stack, HolderLookup.Provider access, int list, String id, int action) {
  if (list < 0 || list > 1 || action < 0 || action > 2) return false;
  CompoundTag custom=root(stack);
  if(custom.contains(JOURNAL) && !(custom.get(JOURNAL) instanceof CompoundTag)) return false;
  CompoundTag mod=custom.getCompound(JOURNAL).orElseGet(CompoundTag::new);
  String bucket=key(list);
  if(mod.contains(bucket) && !(mod.get(bucket) instanceof CompoundTag)) return false;
  if(mod.contains("Expected") && !(mod.get("Expected") instanceof CompoundTag)) return false;
  CompoundTag originals=mod.getCompound(bucket).orElseGet(CompoundTag::new);
  CompoundTag expected=mod.getCompound("Expected").orElseGet(CompoundTag::new);
  if(expected.contains(bucket) && !(expected.get(bucket) instanceof CompoundTag)) return false;
  CompoundTag levels=expected.getCompound(bucket).orElseGet(CompoundTag::new);
  Row row = rows(stack,access).stream().filter(r -> r.list==list && r.id.equals(id)).findFirst().orElse(null);
  if(row==null || !row.known) return false;
  boolean recorded=originals.contains(id);
  if(recorded!=levels.contains(id)) return false;
  if(recorded) {
   if(!(originals.get(id) instanceof IntTag) || !(levels.get(id) instanceof IntTag)) return false;
   int last=levels.getInt(id).orElse(0);
   if(last!=row.level || last<0 || last>=row.original || row.original>255) return false;
  }
  boolean restore=action==2;
  boolean lower=action==0;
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
  Holder<Enchantment> holder=access.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(net.minecraft.resources.ResourceKey.create(Registries.ENCHANTMENT,ResourceLocation.parse(id)));
  ItemEnchantments.Mutable mutable=new ItemEnchantments.Mutable(stack.getOrDefault(type(list),ItemEnchantments.EMPTY)); mutable.set(holder,target); stack.set(type(list),mutable.toImmutable());
  if(custom.isEmpty()) stack.remove(DataComponents.CUSTOM_DATA); else stack.set(DataComponents.CUSTOM_DATA,CustomData.of(custom));
  return true;
 }
}
