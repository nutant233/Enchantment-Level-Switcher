package io.github.nutant.enchantmentlevelswitcher.forge;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import java.util.*;

final class SwitcherScreen extends Screen {
 final UUID token;
 private ItemStack stack;
 private List<EnchantData.Entry> current=List.of(),deleted=List.of();
 private final int[] offsets={0,0};
 private boolean waiting;
 SwitcherScreen(UUID token,ItemStack stack){super(Component.translatable("screen.enchantmentlevelswitcher.title"));this.token=token;this.stack=stack;}
 void update(ItemStack value){stack=value;waiting=false;rebuildWidgets();}
 private int panelWidth(){return Math.min(760,width-16);}
 private int left(){return (width-panelWidth())/2;}
 private int columnWidth(){return (panelWidth()-12)/2;}
 private int visible(){return Math.max(1,(height-110)/58);}
 @Override protected void init(){
  var rows=EnchantData.entries(stack);current=rows.stream().filter(e->e.level()>0).toList();deleted=rows.stream().filter(e->e.level()==0&&e.original()!=null).toList();
  for(int col=0;col<2;col++){
   var list=col==0?current:deleted;offsets[col]=Math.min(offsets[col],Math.max(0,list.size()-visible()));int x=left()+col*(columnWidth()+12);
   for(int i=offsets[col];i<Math.min(list.size(),offsets[col]+visible());i++){
    var row=list.get(i);int y=65+(i-offsets[col])*58;int bw=(columnWidth()-6)/3;
    if(col==0){
     button(x,y+30,bw,"button.enchantmentlevelswitcher.lower",row,EnchantData.Action.LOWER,row.level()>1&&(row.original()==null||row.level()-1<=row.original()));
     button(x+bw+3,y+30,bw,"button.enchantmentlevelswitcher.delete",row,EnchantData.Action.DELETE,true);
     button(x+2*(bw+3),y+30,bw,"button.enchantmentlevelswitcher.restore",row,EnchantData.Action.RESTORE,row.original()!=null);
    }else button(x,y+30,Math.min(100,columnWidth()),"button.enchantmentlevelswitcher.restore",row,EnchantData.Action.RESTORE,true);
   }
  }
  addRenderableWidget(Button.builder(Component.translatable("gui.done"),b->onClose()).bounds(width/2-45,height-28,90,20).build());
 }
 private void button(int x,int y,int w,String key,EnchantData.Entry row,EnchantData.Action action,boolean active){
  Button b=Button.builder(Component.translatable(key),widget->{waiting=true;SwitcherNetwork.edit(token,row.list(),row.id(),action);rebuildWidgets();}).bounds(x,y,w,20).build();
  b.active=active&&!waiting&&EnchantData.registered(row.id());
  b.setTooltip(Tooltip.create(Component.translatable(key).append("\n").append(ClientEvents.name(row)).append("\n").append(Component.translatable("list.enchantmentlevelswitcher."+row.list()))));addRenderableWidget(b);
 }
 @Override public void render(GuiGraphics g,int mouseX,int mouseY,float partial){
  renderBackground(g,mouseX,mouseY,partial);g.drawCenteredString(font,title,width/2,12,0xffffff);g.drawCenteredString(font,stack.getHoverName(),width/2,28,0xaaaaaa);
  for(int col=0;col<2;col++){
   int x=left()+col*(columnWidth()+12);var list=col==0?current:deleted;
   g.drawString(font,Component.translatable(col==0?"screen.enchantmentlevelswitcher.current":"screen.enchantmentlevelswitcher.deleted",list.size()),x,48,0xffdd88);
   for(int i=offsets[col];i<Math.min(list.size(),offsets[col]+visible());i++){
    var row=list.get(i);int y=65+(i-offsets[col])*58;
    g.drawString(font,font.plainSubstrByWidth(ClientEvents.name(row).getString(),columnWidth()),x,y,0xffffff);
    Component status=col==1?Component.translatable("screen.enchantmentlevelswitcher.original",row.original()):row.original()==null?Component.translatable("screen.enchantmentlevelswitcher.currentlevel",row.level()):Component.translatable("screen.enchantmentlevelswitcher.level",row.level(),row.original());
    g.drawString(font,font.plainSubstrByWidth(status.getString(),columnWidth()),x,y+14,0xaaaaaa);
   }
   if(list.size()>visible())g.drawString(font,(offsets[col]+1)+"–"+Math.min(list.size(),offsets[col]+visible())+" / "+list.size(),x,height-40,0xaaaaaa);
  }
  super.render(g,mouseX,mouseY,partial);
 }
 @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical){if(y>=60&&y<height-35){int col=x>=left()+columnWidth()+6?1:0;int size=col==0?current.size():deleted.size();offsets[col]=Math.max(0,Math.min(Math.max(0,size-visible()),offsets[col]-(int)Math.signum(vertical)));rebuildWidgets();return true;}return super.mouseScrolled(x,y,horizontal,vertical);}
 @Override public boolean isPauseScreen(){return false;}
 @Override public void onClose(){SwitcherNetwork.close(token);super.onClose();}
}
