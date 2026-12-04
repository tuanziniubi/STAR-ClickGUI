package dev.prismclickgui;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;

final class Paint {
    static final int TEXT = 0xFFF2F4FF, MUTED = 0xFFC0C9E0;
    private Paint() {}

    static int tint(int rgb, int alpha) { return alpha << 24 | (rgb & 0xFFFFFF); }
    static int fade(int color, float opacity) { return tint(color, Math.round((color >>> 24) * opacity)); }
    static int mix(int a, int b, float n) {
        return (Math.round((a >> 16 & 255) * (1 - n) + (b >> 16 & 255) * n) << 16)
                | (Math.round((a >> 8 & 255) * (1 - n) + (b >> 8 & 255) * n) << 8)
                | Math.round((a & 255) * (1 - n) + (b & 255) * n);
    }
    static float width(Font font, String s, float size) { return PrismFont.width(s,size); }
    static String fit(Font font, String s, float max, float size) {
        if (width(font, s, size) <= max) return s;
        if (width(font, "…", size) > max) return "";
        int end = s.length();
        do { end = s.offsetByCodePoints(end, -1); }
        while (end > 0 && width(font, s.substring(0, end) + "…", size) > max);
        return s.substring(0, end) + "…";
    }
    static void text(GuiGraphics g, Font font, String s, float x, float y, float size, int color) {
        PrismFont.draw(g,s,x,y,size,color);
    }
    static void round(GuiGraphics g, float x, float y, float w, float h, float radius, int color) {
        if (w <= 0 || h <= 0 || (color >>> 24) == 0) return;
        float r = Math.max(0, Math.min(radius, Math.min(w, h) * 0.5f));
        Matrix4f m = g.pose().last().pose();
        VertexConsumer out = g.bufferSource().getBuffer(RenderType.gui());
        // A feather of ~one framebuffer pixel, independent of Minecraft's GUI scale.
        float aa = Math.min(1.35f, 0.9f / Math.max(0.3f,
                (float) net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale() * Math.abs(m.m00())));
        float cx=x+w/2, cy=y+h/2;
        int segments = r == 0 ? 1 : Math.max(3, Math.min(16, (int) Math.ceil(r / 2)));
        int count = r == 0 ? 4 : 4 * (segments + 1);
        float[] boundary = new float[count * 4];
        for (int i=0; i<count; i++) {
            int corner = r == 0 ? i : i / (segments + 1);
            float angle = r == 0 ? (float)(-Math.PI * .75 + corner * Math.PI * .5)
                    : (float)(-Math.PI + (corner + (i % (segments + 1)) / (double) segments) * Math.PI * .5);
            float dx=(float)Math.cos(angle), dy=(float)Math.sin(angle);
            float ox=(corner==0 || corner==3) ? x+r : x+w-r;
            float oy=corner<2 ? y+r : y+h-r;
            int k=i*4;
            boundary[k]=ox+dx*r; boundary[k+1]=oy+dy*r;
            boundary[k+2]=boundary[k]+dx*aa; boundary[k+3]=boundary[k+1]+dy*aa;
        }
        int clear=color & 0xFFFFFF;
        for (int i=0; i<count; i++) {
            int j=i*4,k=((i+1)%count)*4;
            // The render type consumes quads: the repeated center vertex makes a triangle.
            vertex(out,m,cx,cy,color); vertex(out,m,boundary[k],boundary[k+1],color);
            vertex(out,m,boundary[j],boundary[j+1],color); vertex(out,m,cx,cy,color);
            vertex(out,m,boundary[j],boundary[j+1],color); vertex(out,m,boundary[j+2],boundary[j+3],clear);
            vertex(out,m,boundary[k+2],boundary[k+3],clear); vertex(out,m,boundary[k],boundary[k+1],color);
        }
    }
    private static void vertex(VertexConsumer out, Matrix4f m, float x, float y, int color) {
        out.vertex(m,x,y,0).color(color).endVertex();
    }
    static void shadow(GuiGraphics g, float x, float y, float w, float h, float radius, float alpha) {
        if (Glass.shadow(g,x,y,w,h,radius,alpha)) return;
        round(g,x-4,y-2,w+8,h+9,radius+4,fade(0x26000000,alpha));
        round(g,x-2,y-1,w+4,h+5,radius+2,fade(0x40000000,alpha));
    }
}
