package com.maidweapon.port.client;

import static com.maidweapon.port.fox.challenge.BlackFoxRitualTiming.*;
import static com.maidweapon.port.network.BlackFoxRitualNetwork.*;

import com.maidweapon.port.ContractBladeMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** First-person ink matte over the existing world, not a portal entity or a forced camera. */
@EventBusSubscriber(modid=ContractBladeMod.ID,value=Dist.CLIENT,bus=EventBusSubscriber.Bus.GAME)
public final class BlackFoxVoidOverlay {
    private static final int COLUMNS=112, ROWS=64;
    private static final float[][] FIELD = field();

    @SubscribeEvent public static void drawHud(RenderGuiEvent.Post event) {
        if (Minecraft.getInstance().screen instanceof ReceivingLevelScreen) return;
        draw(event.getGuiGraphics());
    }

    @SubscribeEvent public static void drawLoading(ScreenEvent.Render.Post event) {
        if (event.getScreen() instanceof ReceivingLevelScreen) draw(event.getGuiGraphics());
    }

    private static void draw(GuiGraphics gui) {
        var mc=Minecraft.getInstance();
        if (mc.player==null) return;
        var receipt=receipt(mc.player);
        if (receipt==null || receipt.view().phase()==CLEAR) return;
        float age=(System.nanoTime()-receipt.received())/50_000_000f;
        int phase=receipt.view().phase();
        if (phase==PREVIEW && age>18 || phase==SWALLOW && age>TRANSFER+70 || phase==ARRIVE && age>REVEAL) return;
        // Use the opaque end of the mask across dimension transfer; only the recipient sees it.
        var pose=gui.pose();
        pose.pushPose(); pose.translate(0,0,500);
        try {
            if (phase==PREVIEW) {
                matte(gui,receipt.view().edge()*.007f);
            } else if (phase==SWALLOW) {
                matte(gui,ink(age));
                if (age>=CUT) fissure(gui, Math.clamp((age-CUT+1)/7f,0f,1f), 1f);
            } else {
                float open=Math.clamp(age/REVEAL,0f,1f);
                matte(gui,1-ink(open*SWALLOW_TICKS));
                fissure(gui,1f,1-open);
            }
        } finally { pose.popPose(); }
    }

    private static void matte(GuiGraphics gui, float amount) {
        int width=gui.guiWidth(),height=gui.guiHeight();
        if (amount<=0) return;
        if (amount>=.998f) {
            gui.fill(0,0,width,height,0xFF030205);
            return;
        }
        // Scanline runs keep draw calls bounded; the perturbed edge eats geometry rather than dimming it.
        for (int y=0;y<ROWS;y++) {
            int start=-1;
            for (int x=0;x<=COLUMNS;x++) {
                boolean covered=x<COLUMNS && FIELD[y][x]<amount;
                if (covered && start<0) start=x;
                else if (!covered && start>=0) {
                    gui.fill(start*width/COLUMNS,y*height/ROWS,x*width/COLUMNS,(y+1)*height/ROWS,0xFF030205);
                    start=-1;
                }
            }
        }
    }

    private static float[][] field() {
        var f=new float[ROWS][COLUMNS];
        for (int y=0;y<ROWS;y++) for (int x=0;x<COLUMNS;x++) {
            double nx=(x+.5)/COLUMNS*2-1, ny=(y+.5)/ROWS*2-1;
            double edge=1-Math.max(Math.abs(nx),Math.abs(ny));
            double rag=.09*Math.sin(13*nx+9*ny)+.047*Math.sin(35*nx-16*ny)
                    +.019*Math.sin(77*nx+41*ny);
            f[y][x]=(float)Math.clamp(edge+rag*(1.04-edge),.002,.997);
        }
        return f;
    }

    private static void fissure(GuiGraphics g, float spread, float alpha) {
        if (spread<=0 || alpha<=0) return;
        int w=g.guiWidth(),h=g.guiHeight(),half=(int)(w*.25f*spread);
        int step=Math.max(1,w/180), cy=h/2;
        for (int x=-half;x<half;x+=step) {
            double u=(double)x/Math.max(half,1);
            float taper=(float)Math.pow(Math.max(0,1-u*u),1.1);
            int y=cy+(int)(u*h*.013+Math.sin(u*6.8)*h*.005);
            int glow=(int)(taper*Math.max(1,h*.019));
            int core=(int)(taper*Math.max(1,h*.004));
            int left=w/2+x, right=Math.min(w/2+half,left+step);
            g.fill(left,y-glow-1,right,y+glow+2,(int)(65*alpha*taper)<<24|0x75112D);
            g.fill(left,y-core-1,right,y+core+1,(int)(195*alpha*taper)<<24|0xC32246);
            g.fill(left,y,right,y+1,(int)(245*alpha*taper)<<24|0xFAD5DE);
        }
    }

    private BlackFoxVoidOverlay() {}
}
