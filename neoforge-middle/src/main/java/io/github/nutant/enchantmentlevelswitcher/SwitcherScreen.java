package io.github.nutant.enchantmentlevelswitcher;

import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

public final class SwitcherScreen extends Screen {
 SwitcherMod.State state;
 private final int[] offsets={0,0};
 private List<EditData.Row> current=List.of(),deleted=List.of();
 private boolean waiting;
 SwitcherScreen(SwitcherMod.State state) { super(Component.translatable("screen.enchantmentlevelswitcher.title")); this.state=state; }
 void update(SwitcherMod.State value) { state=value; waiting=false; rebuildWidgets(); }
 private int visible() { return Math.max(1,(height-110)/46); }
 private int left() { return Math.max(8,(width-Math.min(760,width-16))/2); }
 private int columnWidth() { return (Math.min(760,width-16)-12)/2; }
 @Override protected void init() {
  if(minecraft.level==null) return;
  var rows=EditData.rows(state.stack(),minecraft.level.registryAccess()); current=rows.stream().filter(r->r.level()>0).toList(); deleted=rows.stream().filter(r->r.level()==0 && r.recorded()).toList();
  for(int col=0;col<2;col++) {
   List<EditData.Row> list=col==0?current:deleted; offsets[col]=Math.min(offsets[col],Math.max(0,list.size()-visible())); int x=left()+col*(columnWidth()+12);
   for(int index=offsets[col];index<Math.min(list.size(),offsets[col]+visible());index++) {
    var row=list.get(index); int y=66+(index-offsets[col])*46;
    if(col==0) {
     button(x,y+16,(columnWidth()-6)/3,"screen.enchantmentlevelswitcher.lower",row,0,row.known() && row.level()>1 && row.level()-1<=row.original());
     button(x+(columnWidth()-6)/3+3,y+16,(columnWidth()-6)/3,"screen.enchantmentlevelswitcher.delete",row,1,row.known());
     button(x+2*((columnWidth()-6)/3+3),y+16,(columnWidth()-6)/3,"screen.enchantmentlevelswitcher.restore",row,2,row.known() && row.recorded() && row.original()>0);
    } else button(x,y+16,Math.min(110,columnWidth()),"screen.enchantmentlevelswitcher.restore",row,2,row.known() && row.original()>0);
   }
  }
  addRenderableWidget(Button.builder(Component.translatable("gui.done"),b->onClose()).bounds(width/2-45,height-28,90,20).build());
 }
 private void button(int x,int y,int w,String key,EditData.Row row,int action,boolean enabled) {
  Button b=Button.builder(Component.translatable(key),widget->{ waiting=true; PacketDistributor.sendToServer(new SwitcherMod.Request(state.token(),state.slot(),row.list(),row.id(),action)); rebuildWidgets(); }).bounds(x,y,w,20).build(); b.active=enabled && !waiting;
  b.setTooltip(Tooltip.create(SwitcherClient.name(row).copy().append("\n").append(Component.translatable(row.list()==0?"screen.enchantmentlevelswitcher.normal":"screen.enchantmentlevelswitcher.stored")).append(row.recorded()?Component.literal("\n").append(row.level()==0?Component.translatable("tooltip.enchantmentlevelswitcher.deleted",SwitcherClient.name(row),row.original()):Component.translatable("tooltip.enchantmentlevelswitcher.entry",SwitcherClient.name(row),row.original(),row.level())):Component.empty()).append(row.known()?Component.empty():Component.translatable("screen.enchantmentlevelswitcher.unknown")))); addRenderableWidget(b);
 }
 @Override public void render(GuiGraphics g,int mouseX,int mouseY,float partial) {
  renderBackground(g,mouseX,mouseY,partial); g.drawCenteredString(font,title,width/2,12,0xFFFFFF);
  g.drawCenteredString(font,state.stack().getHoverName(),width/2,28,0xAAAAAA);
  for(int col=0;col<2;col++) {
   int x=left()+col*(columnWidth()+12); var list=col==0?current:deleted;
   g.drawString(font,Component.translatable(col==0?"screen.enchantmentlevelswitcher.current":"screen.enchantmentlevelswitcher.deleted",list.size()),x,48,0xFFDD88);
   for(int i=offsets[col];i<Math.min(list.size(),offsets[col]+visible());i++) {
    var row=list.get(i); String label=SwitcherClient.name(row).getString()+" "+(row.level()==0?row.original():row.level())+(row.recorded() && row.level()>0?" ← "+row.original():"");
    g.drawString(font,font.plainSubstrByWidth(label,columnWidth()),x,66+(i-offsets[col])*46,row.known()?0xFFFFFF:0xFF7777);
   }
   if(list.size()>visible()) { int top=65,bottom=height-45; g.fill(x+columnWidth()-3,top,x+columnWidth(),bottom,0x88444444); int pos=top+(bottom-top-12)*offsets[col]/Math.max(1,list.size()-visible());g.fill(x+columnWidth()-3,pos,x+columnWidth(),pos+12,0xFFFFFFFF); }
  }
  super.render(g,mouseX,mouseY,partial);
 }
 @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical) { if(y>=60 && y<height-35) { int col=x>=left()+columnWidth()+6?1:0; int size=col==0?current.size():deleted.size(); offsets[col]=Math.clamp(offsets[col]-(int)Math.signum(vertical),0,Math.max(0,size-visible())); rebuildWidgets(); return true; } return super.mouseScrolled(x,y,horizontal,vertical); }
 @Override public boolean isPauseScreen(){return false;}
 @Override public void onClose(){PacketDistributor.sendToServer(new SwitcherMod.Request(state.token(),state.slot(),0,"",3));super.onClose();}
}
