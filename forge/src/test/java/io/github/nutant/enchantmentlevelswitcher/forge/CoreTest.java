package io.github.nutant.enchantmentlevelswitcher.forge;
import net.minecraft.nbt.*;
public final class CoreTest {
    private static void require(boolean value, String message) { if (!value) throw new AssertionError(message); }
    private static void rejectAll(CompoundTag root, String list) {
        CompoundTag before = root.copy();
        for (EnchantData.Action action : EnchantData.Action.values()) {
            require(!EnchantData.apply(root,list,"minecraft:sharpness",action,x->true),"conflict: " + action);
            require(root.equals(before),"conflict must preserve all NBT");
        }
    }
    public static void main(String[] args) {
        CompoundTag root = new CompoundTag(); root.putString("other", "untouched");
        for (String list : EnchantData.LISTS) {
            ListTag values = new ListTag(); CompoundTag e = new CompoundTag();
            e.putString("id","minecraft:sharpness"); e.putShort("lvl",(short)5); e.putString("extra","preserved"); values.add(e); root.put(list,values);
        }
        CompoundTag original = root.copy();
        require(!EnchantData.apply(root,"bad","minecraft:sharpness",EnchantData.Action.DELETE,x->true),"reject invalid list");
        require(root.equals(original),"no-op must not write journal");
        CompoundTag one = new CompoundTag(); ListTag oneList = new ListTag(); CompoundTag oneEntry = new CompoundTag();
        oneEntry.putString("id","minecraft:sharpness"); oneEntry.putShort("lvl",(short)1); oneList.add(oneEntry); one.put("Enchantments",oneList);
        require(!EnchantData.apply(one,"Enchantments","minecraft:sharpness",EnchantData.Action.LOWER,x->true),"lower level one is disabled");
        require(!one.contains(EnchantData.JOURNAL),"failed lower does not journal");
        CompoundTag badOriginals = new CompoundTag(); badOriginals.putInt("minecraft:sharpness",40000);
        CompoundTag badJournal = new CompoundTag(); badJournal.put("Enchantments",badOriginals); one.put(EnchantData.JOURNAL,badJournal);
        CompoundTag malformed = one.copy();
        require(!EnchantData.apply(one,"Enchantments","minecraft:sharpness",EnchantData.Action.RESTORE,x->true),"out of range original rejected");
        require(one.equals(malformed),"malformed original retained without mutation");
        for (int bad=0;bad<4;bad++) {
            CompoundTag invalid=original.copy();
            if(bad==0)invalid.putString(EnchantData.JOURNAL,"keep");
            if(bad==1){CompoundTag j=new CompoundTag();j.putString("Enchantments","keep");invalid.put(EnchantData.JOURNAL,j);}
            if(bad==2)invalid.putString("Enchantments","keep");
            if(bad==3){CompoundTag o=new CompoundTag();o.putDouble("minecraft:sharpness",5.9);CompoundTag j=new CompoundTag();j.put("Enchantments",o);invalid.put(EnchantData.JOURNAL,j);}
            CompoundTag before=invalid.copy();
            require(!EnchantData.apply(invalid,"Enchantments","minecraft:sharpness",EnchantData.Action.LOWER,x->true),"malformed paths rejected");
            require(!EnchantData.apply(invalid,"Enchantments","minecraft:sharpness",EnchantData.Action.RESTORE,x->true),"malformed restore rejected");
            require(invalid.equals(before),"malformed NBT preserved exactly");
        }
        for (String list : EnchantData.LISTS) {
            require(EnchantData.apply(root,list,"minecraft:sharpness",EnchantData.Action.LOWER,x->true),"lower");
            require(EnchantData.apply(root,list,"minecraft:sharpness",EnchantData.Action.LOWER,x->true),"lower twice");
            require(root.getCompound(EnchantData.JOURNAL).getCompound(list).getInt("minecraft:sharpness")==5,"original never overwritten");
            require(EnchantData.apply(root,list,"minecraft:sharpness",EnchantData.Action.RESTORE,x->true),"restore lowered");
            require(root.getList(list,10).getCompound(0).getString("extra").equals("preserved"),"entry metadata preserved");
            require(EnchantData.apply(root,list,"minecraft:sharpness",EnchantData.Action.DELETE,x->true),"delete independently");
            CompoundTag deleted = root.getCompound(EnchantData.JOURNAL).getCompound("Expected").getCompound(list);
            require(deleted.contains("minecraft:sharpness",Tag.TAG_INT) && deleted.getInt("minecraft:sharpness")==0,"expected absence");
            CompoundTag replaced = root.copy();
            replaced.put(list,original.get(list).copy());
            rejectAll(replaced,list);
            require(!root.contains(list),"empty vanilla list cleaned");
            CompoundTag before = root.copy();
            require(!EnchantData.apply(root,list,"minecraft:sharpness",EnchantData.Action.RESTORE,x->false),"unknown blocked");
            require(root.equals(before),"unknown record retained exactly");
            require(EnchantData.entries(root).stream().anyMatch(e->e.list().equals(list)&&e.level()==0),"deleted row visible");
            require(EnchantData.apply(root,list,"minecraft:sharpness",EnchantData.Action.RESTORE,x->true),"restore deleted");
        }
        require(!root.contains(EnchantData.JOURNAL),"empty journal removed");
        CompoundTag raised=original.copy();
        require(EnchantData.apply(raised,"Enchantments","minecraft:sharpness",EnchantData.Action.LOWER,x->true),"initial lower");
        for (int external : new int[]{2,5,6,10}) {
            raised.getList("Enchantments",10).getCompound(0).putShort("lvl",(short)external);
            rejectAll(raised,"Enchantments");
        }
        raised.remove("Enchantments");
        rejectAll(raised,"Enchantments");
        require(EnchantData.apply(raised,"StoredEnchantments","minecraft:sharpness",EnchantData.Action.LOWER,x->true),"independent list");
        raised.getCompound(EnchantData.JOURNAL).remove("Expected");
        rejectAll(raised,"StoredEnchantments");
        CompoundTag duplicate=original.copy();duplicate.getList("Enchantments",10).add(duplicate.getList("Enchantments",10).getCompound(0).copy());
        CompoundTag duplicateBefore=duplicate.copy();
        require(!EnchantData.apply(duplicate,"Enchantments","minecraft:sharpness",EnchantData.Action.DELETE,x->true),"ambiguous duplicates rejected");
        require(duplicate.equals(duplicateBefore),"duplicate unchanged");
        require(root.getString("other").equals("untouched"),"unrelated NBT untouched");
        require(root.getList("Enchantments",10).getCompound(0).getShort("lvl")==5,"original restored");
        System.out.println("CoreTest passed: both vanilla lists, immutable originals, downgrade/delete/restore, unknown IDs, cleanup, unrelated NBT");
    }
}
