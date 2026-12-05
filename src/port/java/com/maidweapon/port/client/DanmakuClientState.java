package com.maidweapon.port.client;
import com.maidweapon.port.danmaku.DanmakuForm;
import com.maidweapon.port.network.NativeDanmakuNetwork;
import com.maidweapon.port.storage.NativeChannelService;
import net.minecraft.client.Minecraft;
import java.util.UUID;
public final class DanmakuClientState{
    private static UUID ticket;
    private static DanmakuForm selected=DanmakuForm.NEEDLE;
    private static NativeDanmakuNetwork.Status status(){
        var p=Minecraft.getInstance().player;
        if(p==null||!p.isAlive()||p.isSpectator())return null;
        var s=NativeDanmakuNetwork.cached(p);var ref=NativeChannelService.displayReference(p.getMainHandItem());
        if(s==null||s.ticket()==null||ref==null||!s.ticket().equals(ref.ticket()))return null;
        if(!s.ticket().equals(ticket)){ticket=s.ticket();selected=DanmakuForm.NEEDLE;}
        return s;
    }
    public static boolean available(){return status()!=null;}
    public static boolean autoAvailable(){return available();}
    public static String binding(){var s=status();return s==null?"":s.ticket().toString();}
    public static int mastery(){var s=status();return s==null?0:s.mastery();}
    public static DanmakuForm selected(){status();return selected;}
    public static void select(DanmakuForm form){if(available()&&form!=null)selected=form;}
    private DanmakuClientState(){}
}
