package com.maidweapon.port.client;

import com.maidweapon.port.init.PortDataTypes;
import com.maidweapon.port.item.NativeContractSwordItem;
import com.maidweapon.port.network.NativeCompanionNetwork;
import com.maidweapon.port.storage.NativeChannelService;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/** Read-only selection UI: no local stack edits, entity previews or snapshot payloads. */
public final class NativeChannelScreen extends Screen {
    private record Choice(UUID ticket,Component label){}
    private final UUID expected;
    private final List<Choice> choices;
    private int page;
    private int pageSize=5;

    private NativeChannelScreen(UUID expected,List<Choice> choices){
        super(Component.translatable("maid_weapon.native.channel.title"));
        this.expected=expected;this.choices=List.copyOf(choices);
    }
    public static void open(Minecraft mc){
        var player=mc.player;
        if(player==null)return;
        var stack=player.getMainHandItem();
        if(!com.maidweapon.port.item.NativeCarriers.formalWeapon(stack))return;
        var selected=NativeChannelService.displayReference(stack);
        var channels=stack.get(PortDataTypes.CONTRACT_CHANNELS.get());
        if(selected==null||channels==null||!selected.owner().equals(player.getUUID()))return;
        var options=new ArrayList<Choice>();
        channels.external().ifPresent(ref->options.add(new Choice(ref.ticket(),Component.translatable("maid_weapon.native.channel.external"))));
        for(var channel:channels.intrinsic()){
            // Internal origin IDs are displayed as data, not interpreted as executable commands.
            if(channel.id().getNamespace().equals("maid_weapon_port_probe"))continue;
            options.add(new Choice(channel.reference().ticket(),Component.translatable("maid_weapon.native.channel.intrinsic",channel.id().toString())));
        }
        if(options.size()>1&&options.stream().anyMatch(c->c.ticket().equals(selected.ticket())))
            mc.setScreen(new NativeChannelScreen(selected.ticket(),options));
    }
    private int pages(){return (choices.size()+pageSize-1)/pageSize;}
    @Override protected void init(){
        pageSize=Math.max(1,Math.min(5,(height-95)/24));
        page=Math.min(page,pages()-1);
        int w=Math.min(300,width-24),x=(width-w)/2;
        for(int i=0;i<pageSize&&page*pageSize+i<choices.size();i++){
            Choice choice=choices.get(page*pageSize+i);
            boolean selected=choice.ticket().equals(expected);
            var label=selected?Component.translatable("maid_weapon.native.channel.current",choice.label()):choice.label();
            var button=addRenderableWidget(Button.builder(label,b->{
                if(minecraft!=null&&minecraft.getConnection()!=null){
                    PacketDistributor.sendToServer(new NativeCompanionNetwork.SelectChannel(expected,choice.ticket()));
                    onClose();
                }
            }).bounds(x,48+i*24,w,20).build());
            button.active=!selected;
        }
        int navY=48+pageSize*24+2;
        addRenderableWidget(Button.builder(Component.literal("<"),b->{page--;rebuildWidgets();}).bounds(x,navY,30,20).build()).active=page>0;
        addRenderableWidget(Button.builder(Component.literal(">"),b->{page++;rebuildWidgets();}).bounds(x+w-30,navY,30,20).build()).active=page+1<pages();
    }
    @Override public void tick(){
        if(minecraft==null||minecraft.player==null||minecraft.getConnection()==null){onClose();return;}
        var selected=NativeChannelService.displayReference(minecraft.player.getMainHandItem());
        if(selected==null||!expected.equals(selected.ticket()))onClose();
    }
    @Override public void render(GuiGraphics graphics,int mouseX,int mouseY,float partialTick){
        renderBackground(graphics,mouseX,mouseY,partialTick);
        graphics.drawCenteredString(font,title,width/2,16,0xFFFFFF);
        graphics.drawCenteredString(font,Component.translatable("maid_weapon.native.channel.hint"),width/2,31,0xD6B9CC);
        graphics.drawCenteredString(font,Component.translatable("maid_weapon.native.channel.page",page+1,pages()),width/2,56+pageSize*24,0xFFFFFF);
        super.render(graphics,mouseX,mouseY,partialTick);
    }
    @Override public boolean isPauseScreen(){return false;}
}
