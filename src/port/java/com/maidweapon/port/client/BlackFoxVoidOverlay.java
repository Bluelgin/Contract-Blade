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
        if (receipt==null) return;
        if (receipt.view().phase()==PREVIEW || receipt.view().phase()==CLEAR) {
            if (BlackFoxRiftRefraction.applied()) return;
            float amount=BlackFoxRiftRefraction.amount();
            if (amount<.008f) return;
            matte(gui,amount);
            var at=BlackFoxRiftRefraction.fallbackCenter;
            if (at!=null && Math.abs(at.x)<1.2 && Math.abs(at.y)<1.2) {
                int x=(int)((at.x*.5+.5)*gui.guiWidth()), y=(int)((.5-at.y*.5)*gui.guiHeight());
                var beat=BlackFoxRiftRefraction.beat;
                int half=Math.max(5,gui.guiHeight()/12);
                if (beat.torn()) {
                    int width=Math.max(2,(int)(gui.guiWidth()/68f*beat.aperture()));
                    gui.fill(x-width,y-half,x+width+1,y+half,0xFF150713);
                    gui.fill(x-width,y-half,x-width+1,y+half,0xFFBD3159);
                    gui.fill(x+width,y-half,x+width+1,y+half,0xFFE8A3BA);
                } else if (beat.trace()>0) {
                    gui.fill(x,y-half,x+1,y-half+(int)(2*half*beat.trace()),0xFFE8A3BA);
                }
            }
            return;
        }
        float age=(System.nanoTime()-receipt.received())/50_000_000f;
        int phase=receipt.view().phase();
        if (phase==PREVIEW && age>18 || phase==SWALLOW && age>TRANSFER+70 || phase==ARRIVE && age>REVEAL) return;
        // Use the opaque end of the mask across dimension transfer; only the recipient sees it.
        var pose=gui.pose();
        pose.pushPose(); pose.translate(0,0,500);
        try {
            if (phase==SWALLOW) matte(gui,.88f + .12f*ink(age));
            else {
                float open=Math.clamp(age/REVEAL,0f,1f);
                matte(gui,1-ink(open*SWALLOW_TICKS));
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

    private BlackFoxVoidOverlay() {}
}
