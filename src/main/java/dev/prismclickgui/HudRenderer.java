package dev.prismclickgui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import static dev.prismclickgui.PrismConfig.Widget.*;

final class HudRenderer {
    private static final Progress HEALTH=new Progress(), BUILD=new Progress();
    private static final Object PREVIEW_PLAYER=new Object(), PREVIEW_BRIDGE=new Object();
    private static final Progress SAMPLE_HEALTH=new Progress(), SAMPLE_BUILD=new Progress();
    private static final String BRAND="STAR  /  "+PrismMod.VERSION;
    private HudRenderer() {}

    private static final class Progress {
        Object subject;
        float value;
        long time;
        float update(Object id,float target,float initial) {
            long now=System.nanoTime();
            if (!id.equals(subject)) { subject=id; value=initial; }
            else {
                float dt=Math.min(.1f,(now-time)*1e-9f);
                value+=(target-value)*(1f-(float)Math.exp(-12f*dt));
                if (Math.abs(value-target)<.001f) value=target;
            }
            time=now;
            return value;
        }
        void clear() { subject=null; }
    }

    static void render(Minecraft mc, GuiGraphics g, int w, int h, PrismConfig c) {
        if (mc.player == null || mc.level == null || mc.options.hideGui || mc.options.renderDebug) {
            HEALTH.clear(); BUILD.clear(); return;
        }
        PrismFont.weight(c.effectiveHudWeight());
        boolean show=!(mc.screen instanceof ClickScreen);
        Player target=c.style(PLAYER).enabled && !mc.isLocalServer() ? lookingAt(mc,c.range) : null;
        Activity.Bridge placement=show && c.bridgePopup ? Activity.bridge() : null;
        if (show) Glass.prepare(g,
                blur(c,WATERMARK)||blur(c,STATS)||blur(c,MODULES)||blur(c,ACTIVITY)
                || (target!=null && c.style(PLAYER).blur>0)
                || (placement!=null && c.style(ACTIVITY).blur>0),true);
        float shadow=c.hudShadow/100f;
        g.drawManaged(() -> {
            Font f = mc.font;
            float shortSide = Math.min(mc.getWindow().getWidth(), mc.getWindow().getHeight());
            // Keep HUD size independent of the vanilla GUI scale. The atlas is sampled directly at framebuffer resolution.
            float unit = Math.max(1f, shortSide / 540f) / (float) mc.getWindow().getGuiScale();
            // Minecraft's GUI width is rounded up. Anchor to the physical edge instead.
            float right = w;
            float gap = 5 * unit;
            float watermarkRight = 0, statsRight = 0, nextY = gap;
            if (c.style(WATERMARK).enabled) {
                if (c.watermarkMode == PrismConfig.WatermarkMode.CENTER) {
                    // Full-screen mode owns the centre of the screen; the corner slot stays free for other widgets.
                    centerMark(g,f,c,w,h,show,shadow);
                } else {
                    float s = effective(c, WATERMARK, unit, w, h);
                    float ft = font(c,WATERMARK);
                    watermarkRight = gap + s * pill(g,f,BRAND,gap,nextY,(w-2*gap)/s,ft,c.style(WATERMARK),s,1,show,shadow);
                    nextY += s * (11 + 10 * ft) + gap;
                }
            }
            if (c.style(STATS).enabled) {
                float s = effective(c, STATS, unit, w, h), ft = font(c,STATS);
                if (nextY + s * (11 + 10 * ft) < h * .5f) {
                    statsRight = gap + s * pill(g,f,stats(mc,c),gap,nextY,(w-2*gap)/s,ft,c.style(STATS),s,1,show,shadow);
                    nextY += s * (11 + 10 * ft) + gap;
                }
            }
            if (c.style(ACTIVITY).enabled) {
                float s=effective(c,ACTIVITY,unit,w,h), ft=font(c,ACTIVITY);
                if (nextY+s*(11+10*ft)<h*.56f) {
                    statsRight=Math.max(statsRight,gap+s*pill(g,f,Activity.label(c),gap,nextY,(w-2*gap)/s,ft,c.style(ACTIVITY),s,1,show,shadow));
                    nextY+=s*(11+10*ft)+gap;
                }
            }
            if (c.style(MODULES).enabled) {
                float s=effective(c,MODULES,unit,w,h), ft=font(c,MODULES);
                List<String> rows = rows(c,f,ft,false);
                float longest = (rows.stream().mapToDouble(v -> Paint.width(f,v,ft)).max().orElse(0) > 0)
                        ? (float) rows.stream().mapToDouble(v -> Paint.width(f,v,ft)).max().orElse(0) + 10 : 0;
                float width=Math.min(w*.49f,s*longest);
                float top=right-width >= Math.max(watermarkRight,statsRight)+gap ? gap : nextY;
                drawRows(g,f,rows,right-width,top,width/s,ft,c.style(MODULES),s,1,show,c);
            }
            float bridgeHeight=placement==null?0:(31+12*font(c,ACTIVITY))*effective(c,ACTIVITY,unit,w,h)+gap;
            if (target!=null) {
                float s=effective(c,PLAYER,unit,w,h), ft=font(c,PLAYER);
                float cw=Math.min(w*.6f,Math.max(146,112*ft)*s);
                float cy=Math.max(gap,Math.min(h*.66f,h-(32+20*ft)*s-gap-bridgeHeight));
                PlayerInfo info=mc.getConnection().getPlayerInfo(target.getUUID());
                var skin=info==null ? DefaultPlayerSkin.getDefaultSkin(target.getUUID()) : info.getSkinLocation();
                float hp=target.getHealth(), max=target.getMaxHealth(), ratio=fraction(hp,max);
                card(g,f,(w-cw)/2,cy,cw/s,target.getGameProfile().getName(),skin,hp,max,
                        HEALTH.update(target.getUUID(),ratio,ratio),c,s,1,show);
            } else HEALTH.clear();
            if (show) ToggleNotice.render(g,f,w,h,unit,c);
            if (placement!=null) {
                float s=effective(c,ACTIVITY,unit,w,h), ft=font(c,ACTIVITY);
                float ww=Math.min(w*.64f,Math.max(140,138*ft)*s);
                float y=Math.max(gap,Math.min(h*(target==null?.58f:.82f),h-bridgeHeight-gap));
                float ratio=fraction(placement.remaining(),placement.peak());
                buildCard(g,f,(w-ww)/2,y,ww/s,placement.remaining(),placement.bps(),BUILD.update(placement.run(),ratio,placement.peak()>0?1:0),c,s,1,true);
            } else BUILD.clear();
        });
    }
    private static void centerMark(GuiGraphics g,Font f,PrismConfig c,int w,int h,boolean glass,float shadow) {
        var st=c.style(WATERMARK);
        float ft=font(c,WATERMARK);
        String word="STAR";
        // Size follows the HUD scale but is capped so the mark never leaves the screen.
        float size=Math.min(ft*4.2f*Math.max(.6f,c.hudScale/160f), Math.min(w,h)*.30f);
        float width=Paint.width(f,word,size);
        float x=(w-width)*.5f, y=(h-size*.62f)*.5f;
        int alpha=Math.round(st.opacity*.42f);
        int color=Paint.fade(Paint.tint(st.rgb,alpha),1f);
        if (shadow>0) Paint.text(g,f,word,x+size*.035f,y+size*.05f,size,Paint.fade(Paint.tint(0x10131F,Math.round(alpha*shadow)),1f));
        Paint.text(g,f,word,x,y,size,color);
    }
    private static boolean blur(PrismConfig c,PrismConfig.Widget w) { return c.style(w).enabled && c.style(w).blur>0; }
    private static float fraction(float value,float max) {
        return max>0 && Float.isFinite(max) && Float.isFinite(value) ? Math.max(0,Math.min(1,value/max)) : 0;
    }
    private static float effective(PrismConfig c, PrismConfig.Widget widget, float unit, int w, int h) {
        return Math.min(scale(c,widget)*unit, Math.min(w/115f, h/(110f+15*font(c,widget))));
    }
    private static float scale(PrismConfig c, PrismConfig.Widget w) { return c.hudScale * c.style(w).scale / 10000f; }
    private static float font(PrismConfig c, PrismConfig.Widget w) { return c.hudFont * c.style(w).font / 10000f; }
    private static String stats(Minecraft mc,PrismConfig c) {
        PlayerInfo info=mc.getConnection()==null ? null : mc.getConnection().getPlayerInfo(mc.player.getUUID());
        BlockPos p=mc.player.blockPosition();
        String ping=mc.isLocalServer()?c.tr("本地","Local"):info==null?"—":info.getLatency()+" ms";
        return mc.getFps()+" FPS   "+c.tr("延迟","Ping")+" "+ping+"   XYZ "+p.getX()+", "+p.getY()+", "+p.getZ();
    }
    private static List<String> rows(PrismConfig c, Font f, float ft, boolean preview) {
        List<String> labels=new ArrayList<>();
        for (var w:PrismConfig.Widget.values()) if (c.style(w).enabled || preview) labels.add(c.label(w));
        // Features are not Widget entries. Without this the article list never showed the solo scaffold.
        Minecraft mc=Minecraft.getInstance();
        String scaffold=c.tr("自动搭路（单人练习）","Scaffold (solo practice)");
        if (PracticeScaffold.enabled(mc)) labels.add(scaffold+" · "+(c.scaffoldMode==PracticeScaffold.Mode.TELLY?"Telly":"Bridging"));
        else if (preview) labels.add(scaffold+" · Off");
        if (c.bridgePopup) labels.add(c.tr("手动放块 BPS","Manual BPS popup"));
        labels.sort(Comparator.comparingInt((String v)->v.codePointCount(0,v.length())).reversed()
                .thenComparing(Comparator.comparingDouble((String v)->Paint.width(f,v,ft)).reversed()));
        return labels;
    }
    private static void start(GuiGraphics g,float x,float y,float s) {
        g.pose().pushPose(); g.pose().translate(x,y,0); g.pose().scale(s,s,1f);
    }
    private static float pill(GuiGraphics g, Font f,String label,float x,float y,float width,float ft,PrismConfig.Style st,float s,float a,boolean glass,float shadow) {
        String text=Paint.fit(f,label,width-14,ft);
        float w=Math.min(width,Paint.width(f,text,ft)+14);
        start(g,x,y,s);
        backdrop(g,0,0,w,10+10*ft,5,st,a,glass,0x131828,shadow);
        Paint.text(g,f,text,7,5,ft,Paint.fade(st.argb(),a));
        g.pose().popPose(); return w;
    }
    private static void drawRows(GuiGraphics g,Font f,List<String> labels,float x,float y,float width,float ft,PrismConfig.Style st,float s,float a,boolean glass,PrismConfig c) {
        if (width<12) return;
        start(g,x,y,s);
        float height=6+10*ft, top=0;
        int row=0;
        long time=System.nanoTime();
        for (String label: labels) {
            int color=c.rainbow ? Paint.tint(rainbow(time,row,c.rainbowSpeed),st.opacity) : st.argb();
            row++;
            String text=Paint.fit(f,label,width-10,ft); float left=width-Paint.width(f,text,ft)-10;
            backdrop(g,left,top,width-left,height,0,st,a,glass,0x131828,0);
            Paint.round(g,width-2,top,2,height,0,Paint.fade(color,a));
            Paint.text(g,f,text,left+4,top+3,ft,Paint.fade(color,a));
            top+=height;
        }
        g.pose().popPose();
    }
    static int rainbow(long time,int row,int speed) {
        int periodMs=14000-speed*1000;
        float phase=Math.floorMod(time/1_000_000L,periodMs)/(float)periodMs;
        return java.awt.Color.HSBtoRGB((phase+row*.105f)%1f,.54f,1f) & 0xFFFFFF;
    }
    private static void card(GuiGraphics g,Font f,float x,float y,float w,String name,ResourceLocation skin,float hp,float max,float ratio,PrismConfig c,float s,float a,boolean glass) {
        float r=c.radius, ft=font(c,PLAYER), height=25+20*ft;
        int color=Paint.fade(c.style(PLAYER).argb(),a);
        start(g,x,y,s);
        backdrop(g,0,0,w,height,r,c.style(PLAYER),a,glass,0x1A2033,c.cardShadow?c.hudShadow/100f:0);
        int face=Math.max(12,Math.min(28,Math.round(18*ft+5)));
        if (a>.01f) {
            g.flush();
            g.setColor(1,1,1,a);
            try { PlayerFaceRenderer.draw(g,skin,9,6,face,true,false); }
            finally { g.setColor(1,1,1,1); }
        }
        float tx=face+16;
        Paint.text(g,f,Paint.fit(f,name,w-tx-8,ft),tx,6,ft,color);
        String health=max>0 && Float.isFinite(hp) && Float.isFinite(max) ? String.format(Locale.ROOT,"%.1f / %.1f HP",hp,max) : c.tr("血量不可用","Health unavailable");
        Paint.text(g,f,Paint.fit(f,health,w-tx-8,ft),tx,9+10*ft,ft,color);
        meter(g,9,height-9,w-18,ratio,color,a);
        g.pose().popPose();
    }
    private static void buildCard(GuiGraphics g,Font f,float x,float y,float w,int remaining,int bps,float ratio,PrismConfig c,float s,float a,boolean glass) {
        var st=c.style(ACTIVITY);
        float ft=font(c,ACTIVITY), height=31+12*ft;
        int color=Paint.fade(st.argb(),a);
        start(g,x,y,s);
        backdrop(g,0,0,w,height,6,st,a,glass,0x131828,c.hudShadow/100f);
        Paint.text(g,f,Paint.fit(f,c.tr("手动搭路","Manual building")+"   "+bps+" BPS",w-18,ft),9,5,ft,color);
        Paint.text(g,f,Paint.fit(f,c.tr("方块余量：","Blocks left: ")+remaining,w-18,ft*.92f),9,8+10*ft,ft*.92f,color);
        meter(g,9,height-8,w-18,ratio,color,a);
        g.pose().popPose();
    }
    private static void meter(GuiGraphics g,float x,float y,float w,float ratio,int color,float a) {
        Paint.round(g,x,y,w,4,2,Paint.fade(0xA449566E,a));
        Paint.round(g,x,y,w*ratio,4,2,color);
    }
    private static void backdrop(GuiGraphics g,float x,float y,float w,float h,float r,PrismConfig.Style st,float a,boolean glass,int rgb,float shadow) {
        if (shadow>0 && (st.background>0 || (glass&&st.blur>0))) Glass.shadow(g,x,y,w,h,r,a*shadow,3.3f);
        if (glass&&st.blur>0) Glass.panel(g,x,y,w,h,r,st.blur/100f*a);
        int tintAlpha=glass?Math.round(st.background*(1f-.35f*st.blur/100f)):st.background;
        Paint.round(g,x,y,w,h,r,Paint.fade(Paint.tint(st.backgroundColor(rgb),tintAlpha),a));
    }
    static void bridgePreview(GuiGraphics g,Font f,PrismConfig c,float x,float y,float a) {
        int left=48-(int)Math.floorMod(System.nanoTime()/400_000_000L,19);
        buildCard(g,f,x,y,192,left,4,SAMPLE_BUILD.update(PREVIEW_BRIDGE,left/48f,left/48f),c,1,a,true);
    }
    static void preview(GuiGraphics g,Font f,PrismConfig c,PrismConfig.Widget w,float x,float y,float width,float height,float a) {
        var style=c.style(w);
        float s=scale(c,w)*.68f, ft=font(c,w), shadow=c.hudShadow/100f;
        boolean glass=Glass.available();
        // Preserve scale differences; the health preview always fits its allotted height.
        switch (w) {
            case ACTIVITY -> pill(g,f,"8 CPS   4 BPS   "+c.tr("移速 5.61 格/秒","Speed 5.61 blocks/s"),x,y,width/s,ft,style,s,a,glass,shadow);
            case WATERMARK -> pill(g,f,BRAND,x,y,width/s,ft,style,s,a,glass,shadow);
            case STATS -> pill(g,f,"144 FPS   "+c.tr("延迟","Ping")+" 28 ms   XYZ 128, 64, -96",x,y,width/s,ft,style,s,a,glass,shadow);
            case MODULES -> drawRows(g,f,rows(c,f,ft,true),x,y,width/s,ft,style,s,a,glass,c);
            case PLAYER -> {
                s=Math.min(s,Math.max(.1f,height/(26+20*ft)));
                float hp=10f+2f*Math.floorMod(System.nanoTime()/780_000_000L,5);
                var mc=Minecraft.getInstance();
                var skin=mc.player==null ? DefaultPlayerSkin.getDefaultSkin() : mc.player.getSkinTextureLocation();
                card(g,f,x,y,Math.min(Math.max(145,112*ft),width/s),"Alex",skin,hp,20f,
                        SAMPLE_HEALTH.update(PREVIEW_PLAYER,hp/20,hp/20),c,s,a,glass);
            }
        }
    }

    private static Player lookingAt(Minecraft mc, int range) {
        var camera = mc.getCameraEntity();
        if (camera == null) return null;
        Vec3 from = camera.getEyePosition(1f);
        Vec3 movement = camera.getViewVector(1f).scale(range);
        Vec3 to = from.add(movement);
        var block = mc.level.clip(new ClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, camera));
        double maxDistance = range * (double) range;
        if (block.getType() != HitResult.Type.MISS) {
            to = block.getLocation();
            maxDistance = from.distanceToSqr(to);
        }
        if (maxDistance <= 0.0) return null;
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(camera, from, to,
                camera.getBoundingBox().expandTowards(movement).inflate(1.0),
                e -> !e.isSpectator() && e.isPickable(), maxDistance);
        if (hit == null || !(hit.getEntity() instanceof Player other) || other == mc.player
                || !other.isAlive() || other.isInvisibleTo(mc.player) || mc.getConnection() == null
                || mc.getConnection().getPlayerInfo(other.getUUID()) == null) return null;
        return other;
    }
}
