package dev.prismclickgui;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.ShaderInstance;
import org.lwjgl.opengl.GL30;

/** One reduced-resolution backdrop per layer; HUD text and geometry remain native resolution. */
final class Glass {
    static ShaderInstance shader;
    private static TextureTarget a,b;
    private static int width,height;
    private static boolean available;
    private Glass() {}

    static boolean prepare(GuiGraphics g, boolean wanted) { return prepare(g,wanted,false); }
    static boolean prepare(GuiGraphics g, boolean wanted, boolean hud) {
        available=false;
        if (!wanted || shader==null) return false;
        Minecraft mc=Minecraft.getInstance();
        RenderTarget main=mc.getMainRenderTarget();
        width=main.viewWidth; height=main.viewHeight;
        if (width<4 || height<4) return false;
        int divisor=hud?4:2;
        int w=(width+divisor-1)/divisor,h=(height+divisor-1)/divisor;
        // Keep a single allocation size while the GUI is open; each layer captures at most once.
        float stride=hud?1.05f:1.45f;
        g.flush();
        boolean resized=a==null || a.width!=w || a.height!=h;
        if (a==null) {
            a=new TextureTarget(w,h,false,Minecraft.ON_OSX);
            b=new TextureTarget(w,h,false,Minecraft.ON_OSX);
        } else if (resized) {
            a.resize(w,h,Minecraft.ON_OSX); b.resize(w,h,Minecraft.ON_OSX);
        }
        if (resized) { a.setFilterMode(GL30.GL_LINEAR); b.setFilterMode(GL30.GL_LINEAR); }
        ShaderInstance old=RenderSystem.getShader();
        int oldTexture=RenderSystem.getShaderTexture(0);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        try {
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER,main.frameBufferId);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER,a.frameBufferId);
            GlStateManager._glBlitFrameBuffer(0,0,width,height,0,0,w,h,GL30.GL_COLOR_BUFFER_BIT,GL30.GL_LINEAR);
            b.bindWrite(true);
            draw(a.getColorTextureId(),0,0,1,1,0,0,0,0,0,0,1,0,stride/w,0);
            a.bindWrite(true);
            draw(b.getColorTextureId(),0,0,1,1,0,0,0,0,0,0,1,0,0,stride/h);
            available=true;
            return true;
        } finally {
            main.bindWrite(true);
            restore(old,oldTexture);
        }
    }

    static boolean available() { return available; }

    static void panel(GuiGraphics g,float x,float y,float w,float h,float r,float strength) {
        if (available && strength>0) region(g,x,y,w,h,r,strength,0,false);
    }
    static boolean shadow(GuiGraphics g,float x,float y,float w,float h,float r,float opacity) {
        return shadow(g,x,y,w,h,r,opacity,5f);
    }
    static boolean shadow(GuiGraphics g,float x,float y,float w,float h,float r,float opacity,float spread) {
        if (shader==null || opacity<=0) return false;
        region(g,x,y,w,h,r,opacity*.34f,spread,true);
        return true;
    }
    private static void region(GuiGraphics g,float x,float y,float w,float h,float r,float amount,float spread,boolean shadow) {
        if (w<=0 || h<=0) return;
        RenderTarget main=Minecraft.getInstance().getMainRenderTarget();
        width=main.viewWidth; height=main.viewHeight;
        if (width<4 || height<4) return;
        var m=g.pose().last().pose();
        float gui=(float)Minecraft.getInstance().getWindow().getGuiScale();
        float sx=m.m00()*gui,sy=m.m11()*gui;
        float left=x*sx+m.m30()*gui,top=y*sy+m.m31()*gui;
        float ww=w*sx,hh=h*sy,radius=Math.min(r*Math.min(sx,sy),Math.min(ww,hh)*.5f);
        float sigma=Math.max(1,spread*Math.min(sx,sy));
        if (shadow) top+=Math.max(1,2*sy);
        float margin=shadow?3*sigma:1;
        g.flush();
        ShaderInstance old=RenderSystem.getShader();
        int tex=RenderSystem.getShaderTexture(0);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        try {
            draw(shadow?0:a.getColorTextureId(),(left-margin)/width,1-(top+hh+margin)/height,(left+ww+margin)/width,1-(top-margin)/height,
                    left+ww*.5f,height-top-hh*.5f,ww*.5f,hh*.5f,shadow?2:1,radius,amount,sigma,0,0);
        } finally { restore(old,tex); }
    }
    private static void restore(ShaderInstance old,int oldTexture) {
        RenderSystem.setShaderTexture(0,oldTexture);
        RenderSystem.setShader(()->old);
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }
    private static void draw(int texture,float l,float b,float r,float t,float cx,float cy,float hw,float hh,
                             int mode,float radius,float alpha,float sigma,float dx,float dy) {
        RenderSystem.setShader(()->shader);
        RenderSystem.setShaderTexture(0,texture);
        shader.safeGetUniform("Step").set(dx,dy);
        shader.safeGetUniform("Size").set((float)width,(float)height);
        shader.safeGetUniform("Shape").set(cx,cy,hw,hh);
        shader.safeGetUniform("Params").set((float)mode,radius,alpha,sigma);
        var buf=Tesselator.getInstance().getBuilder();
        buf.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX);
        v(buf,l,b); v(buf,r,b); v(buf,r,t); v(buf,l,t);
        // RenderType may disable blending without updating ShaderInstance's BlendMode cache.
        RenderSystem.enableBlend();
        RenderSystem.blendEquation(GL30.GL_FUNC_ADD);
        RenderSystem.blendFuncSeparate(GL30.GL_SRC_ALPHA, GL30.GL_ONE_MINUS_SRC_ALPHA, GL30.GL_ONE, GL30.GL_ONE_MINUS_SRC_ALPHA);
        BufferUploader.drawWithShader(buf.end());
    }
    private static void v(VertexConsumer out,float u,float v) {
        out.vertex(u*2-1,v*2-1,0).uv(u,v).endVertex();
    }
}
