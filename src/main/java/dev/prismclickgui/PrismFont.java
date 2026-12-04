package dev.prismclickgui;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Color;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** Antialiased, framebuffer-sized Noto Sans SC glyphs; independent of the vanilla font manager. */
final class PrismFont {
    private static final int SIDE=512, PAD=2, MAX_PAGES=16;
    private static final float EM=9f;
    private static final String PATH="/assets/prismclickgui/font/noto_sans_sc.ttf";
    private static final Font BASE=load();
    private static final Font METRICS=BASE.deriveFont(64f);
    private static final FontRenderContext FRC=new FontRenderContext(null,true,true);
    private static final Map<Integer,Float> advances=new LinkedHashMap<>(256,.75f,true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Integer,Float> e) { return size()>4096; }
    };
    private static final Map<Long,Glyph> glyphs=new HashMap<>();
    private static final ArrayList<Page> pages=new ArrayList<>();
    private static int serial;
    private static PrismConfig.Weight weight=PrismConfig.Weight.REGULAR;
    static void weight(PrismConfig.Weight value) { weight=value; }
    private static float stroke() { return weight.ordinal()*.023f; }
    private record Glyph(Page page,int u,int v,int w,int h,int left,int top) {}
    private PrismFont() {}

    private static Font load() {
        try (InputStream in=PrismFont.class.getResourceAsStream(PATH)) {
            if (in==null) throw new IllegalStateException("Missing bundled Noto Sans SC");
            return Font.createFont(Font.TRUETYPE_FONT,in);
        } catch (java.io.IOException | java.awt.FontFormatException ex) {
            throw new IllegalStateException("Cannot open bundled Noto Sans SC",ex);
        }
    }
    private static GlyphVector vector(Font font,int cp) {
        return font.createGlyphVector(FRC,new String(Character.toChars(cp)));
    }
    private static float advance(int cp) {
        return advances.computeIfAbsent(cp,k->{var v=vector(METRICS,k);return (float)v.getGlyphPosition(v.getNumGlyphs()).getX()/64f;}) + (cp==' ' ? 0f : stroke()*.68f);
    }
    private static int visible(int cp) {
        if (Character.isISOControl(cp) || Character.getType(cp)==Character.FORMAT) return -1;
        if (Character.isWhitespace(cp)) return ' ';
        return BASE.canDisplay(cp)?cp:0x25A1;
    }
    static float width(String text,float scale) {
        float w=0;
        for (int i=0;i<text.length();) {
            int raw=text.codePointAt(i); i+=Character.charCount(raw);
            int cp=visible(raw); if (cp>=0) w+=advance(cp);
        }
        return w*EM*scale;
    }
    static void draw(GuiGraphics g,String text,float x,float y,float size,int color) {
        if (size<=0 || text.isEmpty() || (color>>>24)==0) return;
        var pose=g.pose().last().pose();
        double physicalY=Math.abs(pose.m11())*Minecraft.getInstance().getWindow().getGuiScale();
        int em=Math.max(12,Math.min(128,4*(int)Math.ceil(EM*size*physicalY/4)));
        float emLogical=EM*size, unit=emLogical/em, pen=x, baseline=y+emLogical*.88f;
        for (int i=0;i<text.length();) {
            int raw=text.codePointAt(i); i+=Character.charCount(raw);
            int cp=visible(raw); if (cp<0) continue;
            if (cp!=' ') {
                Glyph v=lookup(g,cp,em);
                if (v!=null) {
                    float left=pen+v.left*unit, top=baseline+v.top*unit;
                    float right=left+v.w*unit,bottom=top+v.h*unit;
                    float u=v.u/(float)SIDE, t=v.v/(float)SIDE, ue=(v.u+v.w)/(float)SIDE, te=(v.v+v.h)/(float)SIDE;
                    VertexConsumer out=g.bufferSource().getBuffer(v.page.type);
                    vertex(out,pose,left,top,u,t,color); vertex(out,pose,left,bottom,u,te,color);
                    vertex(out,pose,right,bottom,ue,te,color); vertex(out,pose,right,top,ue,t,color);
                }
            }
            pen+=advance(cp)*emLogical;
        }
    }
    private static void vertex(VertexConsumer out,Matrix4f m,float x,float y,float u,float v,int argb) {
        out.vertex(m,x,y,0).color(argb).uv(u,v).uv2(0x00F000F0).endVertex();
    }
    private static Glyph lookup(GuiGraphics g,int cp,int em) {
        long key=((long)weight.ordinal()<<40)|((long)em<<32)|cp;
        Glyph cached=glyphs.get(key); if(cached!=null) return cached;
        GlyphVector shape=vector(BASE.deriveFont((float)em),cp);
        Rectangle bb=shape.getPixelBounds(FRC,0f,0f);
        if (bb.isEmpty()) return null;
        float thickness=em*stroke();
        int pad=PAD+(int)Math.ceil(thickness*.5f);
        int w=bb.width+2*pad,h=bb.height+2*pad;
        if (w>SIDE || h>SIDE) return null;
        Page p=pages.isEmpty()?null:pages.get(pages.size()-1);
        if (p==null || !p.reserve(w,h)) {
            if (pages.size()>=MAX_PAGES) {
                g.flush();
                for (Page page:pages) Minecraft.getInstance().getTextureManager().release(page.id);
                pages.clear(); glyphs.clear();
            }
            p=new Page(); pages.add(p); p.reserve(w,h);
        }
        BufferedImage cpu=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
        Graphics2D brush=cpu.createGraphics();
        try {
            brush.setColor(Color.WHITE);
            brush.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            brush.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS,RenderingHints.VALUE_FRACTIONALMETRICS_ON);
            if (thickness>0) {
                brush.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                brush.setStroke(new java.awt.BasicStroke(thickness,java.awt.BasicStroke.CAP_ROUND,java.awt.BasicStroke.JOIN_ROUND));
                var outline=shape.getOutline(pad-bb.x,pad-bb.y);
                brush.fill(outline); brush.draw(outline);
            } else brush.drawGlyphVector(shape,pad-bb.x,pad-bb.y);
        } finally { brush.dispose(); }
        try (NativeImage patch=new NativeImage(w,h,true)) {
            for(int y=0;y<h;y++) for(int x=0;x<w;x++)
                patch.setPixelRGBA(x,y,(cpu.getRGB(x,y)&0xFF000000)|0x00FFFFFF);
            p.texture.bind();
            patch.upload(0,p.x,p.y,0,0,w,h,true,true,false,false);
        }
        Glyph v=new Glyph(p,p.x,p.y,w,h,bb.x-pad,bb.y-pad);
        glyphs.put(key,v); p.x+=w; p.row=Math.max(p.row,h); return v;
    }
    private static final class Page {
        final DynamicTexture texture;
        final ResourceLocation id;
        final RenderType type;
        int x,y,row;
        Page() {
            texture=new DynamicTexture(new NativeImage(SIDE,SIDE,true)) {
                @Override public void setFilter(boolean blur,boolean mipmap) { super.setFilter(true,false); }
            };
            id=new ResourceLocation(PrismMod.ID,"font_atlas/"+serial++);
            Minecraft.getInstance().getTextureManager().register(id,texture);
            type=RenderType.text(id);
        }
        boolean reserve(int w,int h) {
            if (x+w>SIDE) { y+=row; x=0; row=0; }
            return y+h<=SIDE;
        }
    }
}
