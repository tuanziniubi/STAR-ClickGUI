package dev.prismclickgui;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;

final class ClickScreen extends Screen {
    private enum Group { ALL, MOVE, ATTACK, VISUAL, HUD }
    private enum Row {
        MODULES(Group.HUD), STATS(Group.HUD), PLAYER(Group.VISUAL), WATERMARK(Group.HUD), ACTIVITY(Group.HUD),
        BRIDGE(Group.MOVE), SCAFFOLD(Group.MOVE), OUTLINE(Group.VISUAL), NOTICES(Group.VISUAL);
        final Group group;
        Row(Group group) { this.group=group; }
        PrismConfig.Widget widget() { return switch (this) {
            case MODULES -> PrismConfig.Widget.MODULES;
            case STATS -> PrismConfig.Widget.STATS;
            case PLAYER -> PrismConfig.Widget.PLAYER;
            case WATERMARK -> PrismConfig.Widget.WATERMARK;
            case ACTIVITY -> PrismConfig.Widget.ACTIVITY;
            default -> null;
        }; }
    }
    private record Area(float x,float y,float w,float h) {
        boolean hit(double mx,double my) { return mx>=x && mx<x+w && my>=y && my<y+h; }
    }
    private record Control(Area area,Runnable left,Runnable right) {}
    private record Slider(Area area,float trackX,float trackW,int min,int max,IntConsumer set) {
        void update(double x) { set.accept(PrismConfig.clamp((int)Math.round(min+(x-trackX)*(max-min)/trackW),min,max)); }
    }
    private static final float W=680,H=414;
    private static final float LX=14,LW=262,RX=287,RW=379;
    private static final float ROW_Y=86,ROW_H=35,ROW_STEP=40;
    private static final int[] TEXT_COLORS={0xF6F8FF,0xACBEFF,0xCDF5FF,0x99F2CA,0xFFE0A5,0xFFD6DE,0xCDABFF,0xFFAB9D,0x8791B8,0x303957,0x192239,0x080C16};
    private static final int[] BACK_COLORS={0x131828,0x222C47,0x352A56,0x602C43,0x40291C,0x183C37,0x204262,0x3C495E,0x777E97,0xA4B5D0,0xE7ECFA,0xF7F8FF};
    private final PrismConfig cfg;
    private final Screen parent;
    private final List<Control> controls=new ArrayList<>();
    private final List<Slider> sliders=new ArrayList<>();
    private final EnumMap<Row,Float> switches=new EnumMap<>(Row.class);
    private Group group=Group.ALL;
    private Row detail;
    private Slider dragging;
    private PrismConfig.Motion motion;
    private long opening=System.nanoTime(),lastFrame;
    private boolean listening,blockCloseKey=true;
    private float ox,oy,scale=1,opacity=1,dt=1;
    private double mx,my;

    private ClickScreen(PrismConfig config,Screen parent) {
        super(Component.literal("STAR ClickGUI"));
        cfg=config; this.parent=parent; motion=cfg.motion;
        for (Row row:Row.values()) switches.put(row,enabled(row)?1f:0f);
    }
    static void open(Minecraft mc,PrismConfig cfg,Screen parent) { mc.setScreen(new ClickScreen(cfg,parent)); }
    @Override protected void init() { dragging=null; }
    @Override public boolean isPauseScreen() { return parent!=null && parent.isPauseScreen(); }
    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public void removed() { cfg.flush(); super.removed(); }
    @Override public void tick() { cfg.autosave(); }

    @Override public void render(GuiGraphics g,int mouseX,int mouseY,float partialTick) {
        var window=minecraft.getWindow();
        float physicalW=window.getWidth(),physicalH=window.getHeight(),gui=(float)window.getGuiScale();
        float base=Math.max(.05f,Math.min((physicalW-86)/W,(physicalH-86)/H)/gui);
        long now=System.nanoTime();
        dt=lastFrame==0?1f:1-(float)Math.exp(-Math.min(.1,(now-lastFrame)/1e9)*19);
        lastFrame=now;
        float p=Math.max(0,Math.min(1,(now-opening)/280_000_000f));
        float eased=1-(1-p)*(1-p)*(1-p);
        scale=base*(motion==PrismConfig.Motion.SCALE?.88f+.12f*eased:1);
        opacity=motion==PrismConfig.Motion.FADE?eased:1;
        ox=(physicalW/gui-W*scale)*.5f;
        oy=(physicalH/gui-H*scale)*.5f+(motion==PrismConfig.Motion.SLIDE?(1-eased)*26*base:0);
        mx=(mouseX-ox)/scale; my=(mouseY-oy)/scale;
        controls.clear(); sliders.clear();
        PrismFont.weight(cfg.fontWeight);
        var key=PrismClient.OPEN.getKey();
        if (key.getType()==InputConstants.Type.KEYSYM && key.getValue()>=GLFW.GLFW_KEY_SPACE && key.getValue()<=GLFW.GLFW_KEY_LAST
                && !InputConstants.isKeyDown(window.getWindow(),key.getValue())) blockCloseKey=false;
        boolean glass=Glass.prepare(g,cfg.guiBlur>0 || (detail!=null && detail.widget()!=null && cfg.style(detail.widget()).blur>0) || (detail==Row.BRIDGE && cfg.style(PrismConfig.Widget.ACTIVITY).blur>0));
        g.drawManaged(()-> {
            Paint.round(g,0,0,width,height,0,Paint.fade(cfg.theme.veil,opacity));
            g.pose().pushPose(); g.pose().translate(ox,oy,0); g.pose().scale(scale,scale,1);
            Paint.shadow(g,0,0,W,H,cfg.guiRadius,opacity);
            if (glass) Glass.panel(g,0,0,W,H,cfg.guiRadius,opacity*cfg.guiBlur/100f);
            box(g,0,0,W,H,cfg.guiRadius,Paint.tint(cfg.theme.surface,glass?250-Math.round(cfg.guiBlur*.94f):250));
            box(g,LX,49,LW,351,rad(11),Paint.tint(cfg.theme.inset,glass&&cfg.guiBlur>0?207:255));
            box(g,RX,49,RW,351,rad(11),Paint.tint(cfg.theme.inset,glass&&cfg.guiBlur>0?207:255));
            text(g,"STAR  /  CLICKGUI",17,17,1.34f,cfg.theme.accent);
            text(g,PrismMod.VERSION,167,20,.85f,cfg.theme.muted);
            button(g,437,12,78,25,tr("全局设置","Settings"),detail==null,()->{detail=null; listening=false;});
            button(g,521,12,99,25,cfg.chinese?"English":"简体中文",false,()->{cfg.chinese=!cfg.chinese; cfg.changed();});
            button(g,626,12,37,25,"×",false,this::onClose);
            list(g);
            if (detail==null) settings(g); else details(g,detail,glass);
            g.pose().popPose();
            ToggleNotice.render(g,font,width,height,Math.max(1f,Math.min(physicalW,physicalH)/540f)/gui,cfg);
        });
    }

    private void list(GuiGraphics g) {
        for (Group item:Group.values()) {
            String label=switch(item) {
                case ALL -> tr("全部","All"); case MOVE -> tr("移动","Move"); case ATTACK -> tr("攻击","Attack");
                case VISUAL -> tr("视觉","Visual"); case HUD -> "HUD";
            };
            button(g,LX+7+item.ordinal()*50,56,47,22,label,item==group,()->group=item);
        }
        int n=0;
        for (Row row:Row.values()) {
            if (group!=Group.ALL && row.group!=group) continue;
            float y=ROW_Y+n++*(group==Group.ALL?34:ROW_STEP-2);
            Area a=new Area(LX+7,y,LW-14,group==Group.ALL?31:ROW_H-2);
            float value=switches.get(row), target=enabled(row)?1:0;
            value+=(target-value)*dt;
            if (Math.abs(value-target)<.002f) value=target;
            switches.put(row,value);
            int fill=Paint.mix(cfg.theme.surface,cfg.theme.accent,detail==row?.17f:a.hit(mx,my)?.10f:.025f);
            box(g,a.x,a.y,a.w,a.h,rad(7),Paint.tint(fill,255));
            if (detail==row) box(g,a.x+2,y+7,2,19,1,Paint.tint(cfg.theme.accent,255));
            text(g,fit(label(row),a.w-66,1.04f),a.x+10,y+11,1.04f,cfg.theme.text);
            renderSwitch(g,a.x+a.w-43,y+9,value);
            controls.add(new Control(a,()->flip(row),()->{detail=detail==row?null:row; listening=false;}));
        }
        if (n==0) text(g,tr("此分组暂无功能。","No modules in this category."),LX+13,112,1.02f,cfg.theme.muted);
    }
    private void renderSwitch(GuiGraphics g,float x,float y,float p) {
        int track=Paint.mix(cfg.theme.line,cfg.theme.accent,p);
        box(g,x,y,34,15,7.5f,Paint.tint(track,255));
        box(g,x+2+p*19,y+2,11,11,5.5f,Paint.tint(Paint.mix(0xD1D7EA,0xFFFFFF,p),255));
    }
    private String label(Row row) {
        var w=row.widget();
        if (w!=null) return cfg.label(w);
        return switch (row) {
            case BRIDGE -> tr("手动放块 BPS 提示","Manual BPS popup");
            case SCAFFOLD -> tr("自动搭路（单人练习）","Scaffold (solo practice)");
            case OUTLINE -> tr("可见箱子 / 床 / 玻璃轮廓","Visible chest / bed / glass");
            case NOTICES -> tr("开关通知","Toggle notices");
            default -> throw new IllegalArgumentException(row.name());
        };
    }
    private boolean enabled(Row row) {
        var w=row.widget();
        if (w!=null) return cfg.style(w).enabled;
        return switch (row) { case BRIDGE -> cfg.bridgePopup; case SCAFFOLD -> PracticeScaffold.enabled(Minecraft.getInstance()); case OUTLINE -> cfg.visibleHighlight; case NOTICES -> cfg.notifications; default -> false; };
    }
    private void flip(Row row) {
        boolean on=!enabled(row);
        if (row==Row.SCAFFOLD) {
            if (on && !PracticeScaffold.start(minecraft)) { detail=row; return; }
            if (!on) PracticeScaffold.stop();
            ToggleNotice.add(label(row),on,cfg);
            return;
        }
        var w=row.widget();
        if (w!=null) cfg.style(w).enabled=on;
        else switch (row) {
            case BRIDGE -> cfg.bridgePopup=on;
            case OUTLINE -> cfg.visibleHighlight=on;
            case NOTICES -> { cfg.notifications=on; if(!on) ToggleNotice.clear(); }
            default -> { }
        }
        cfg.changed();
        ToggleNotice.add(label(row),on,cfg);
    }

    private void settings(GuiGraphics g) {
        text(g,tr("全局设置","Settings"),RX+12,59,1.19f,cfg.theme.text);
        text(g,tr("左键切换 · 右键设置","Left click toggles · Right click opens settings"),RX+12,79,.93f,cfg.theme.muted);
        text(g,tr("界面主题","Theme"),RX+12,104,1f,cfg.theme.text);
        button(g,RX+119,97,108,23,tr("淡色","Light"),cfg.theme==PrismConfig.Theme.LIGHT,()->{cfg.theme=PrismConfig.Theme.LIGHT; cfg.changed();});
        button(g,RX+236,97,130,23,tr("暗色","Dark"),cfg.theme==PrismConfig.Theme.DARK,()->{cfg.theme=PrismConfig.Theme.DARK; cfg.changed();});
        text(g,tr("界面字重","GUI weight"),RX+12,139,1f,cfg.theme.text);
        String[] names=cfg.chinese?new String[]{"细","常规","半粗","粗"}:new String[]{"Thin","Regular","Semibold","Bold"};
        for (var item:PrismConfig.Weight.values()) button(g,RX+92+item.ordinal()*69,132,66,23,names[item.ordinal()],cfg.fontWeight==item,()->{cfg.fontWeight=item; cfg.changed();});
        slider(g,RX+13,189,163,tr("HUD 整体缩放 (%)","HUD scale (%)"),100,225,cfg.hudScale,n->cfg.hudScale=n);
        slider(g,RX+200,189,163,tr("HUD 字号 (%)","HUD text size (%)"),70,180,cfg.hudFont,n->cfg.hudFont=n);
        slider(g,RX+13,227,163,tr("GUI 圆角","GUI corners"),0,28,cfg.guiRadius,n->cfg.guiRadius=n);
        slider(g,RX+200,227,163,tr("GPU 背景模糊 (%)","GPU blur (%)"),0,100,cfg.guiBlur,n->cfg.guiBlur=n);
        text(g,tr("HUD 字重","HUD weight"),RX+12,246,.9f,cfg.theme.text);
        button(g,RX+79,240,49,21,tr("跟随","Match"),cfg.hudWeight==null,()->{cfg.hudWeight=null;cfg.changed();});
        for (var item:PrismConfig.Weight.values()) button(g,RX+134+item.ordinal()*58,240,55,21,names[item.ordinal()],cfg.hudWeight==item,()->{cfg.hudWeight=item;cfg.changed();});
        text(g,tr("开场动画","Opening motion"),RX+12,268,.91f,cfg.theme.text);
        for (var item:PrismConfig.Motion.values()) button(g,RX+13+item.ordinal()*88,286,83,23,tr(item.zh,item.en),cfg.motion==item,()->{cfg.motion=item; cfg.changed(); motion=item; opening=System.nanoTime();});
        text(g,tr("打开界面热键","Open GUI hotkey"),RX+12,316,1f,cfg.theme.text);
        button(g,RX+13,334,175,26,listening?tr("按下新键…","Press a key…"):PrismClient.OPEN.getTranslatedKeyMessage().getString(),listening,()->listening=!listening);
        button(g,RX+196,334,168,26,tr("恢复右 Shift","Reset Right Shift"),false,()->bind(InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_RIGHT_SHIFT)));
        slider(g,RX+13,381,163,tr("HUD 阴影 (%)","HUD shadow (%)"),0,100,cfg.hudShadow,n->cfg.hudShadow=n);
        // One slider drives the backdrop alpha of every HUD widget at once; each widget can still be fine-tuned in its own page.
        slider(g,RX+200,381,163,tr("全部 HUD 底色不透明度","All HUD backdrop opacity"),0,255,cfg.style(PrismConfig.Widget.MODULES).background,
                n->{ for (var style:cfg.styles.values()) style.background=n; });
    }

    private void details(GuiGraphics g,Row row,boolean glass) {
        text(g,fit(label(row),RW-95,1.19f),RX+12,60,1.19f,cfg.theme.text);
        button(g,RX+305,55,61,22,tr("返回","Back"),false,()->detail=null);
        if (row==Row.SCAFFOLD) { scaffoldDetails(g); return; }
        var w=row.widget();
        if (w==null) {
            String a=switch(row) {
                case BRIDGE -> tr("手动放块时显示 BPS 与背包方块余量。","Shows BPS and inventory block counts during manual building.");
                case OUTLINE -> tr("为准星命中的可见箱子、床或玻璃绘制红色轮廓。","Outlines visible chests, beds or glass under the crosshair.");
                case NOTICES -> tr("功能开关时，屏幕右下角显示短暂通知。","Shows a short notification when a module is toggled.");
                default -> "";
            };
            text(g,a,RX+13,95,1f,cfg.theme.muted);
            if (row==Row.BRIDGE) {
                text(g,tr("停止放块 1.2 秒后收起。样式跟随点击 / 移速。","Hides after 1.2 s. Shares the CPS / Speed style."),RX+13,122,1f,cfg.theme.muted);
                PrismFont.weight(cfg.effectiveHudWeight());
                HudRenderer.bridgePreview(g,font,cfg,RX+13,156,opacity);
                PrismFont.weight(cfg.fontWeight);
            }
            if (row==Row.NOTICES) button(g,RX+13,130,149,25,tr("预览通知","Preview notice"),false,()->ToggleNotice.add(label(row),true,cfg));
            return;
        }
        var s=cfg.style(w);
        slider(g,RX+13,106,164,tr("组件缩放 (%)","Widget scale (%)"),60,180,s.scale,n->s.scale=n);
        slider(g,RX+199,106,164,tr("组件字号 (%)","Widget text size (%)"),70,180,s.font,n->s.font=n);
        slider(g,RX+13,140,164,tr("文字不透明度","Text opacity"),0,255,s.opacity,n->s.opacity=n);
        slider(g,RX+199,140,164,tr("底色不透明度","Background opacity"),0,255,s.background,n->s.background=n);
        slider(g,RX+13,174,164,tr("背景模糊 (%)","Background blur (%)"),0,100,s.blur,n->s.blur=n);
        button(g,RX+199,155,166,24,tr("恢复此项默认样式","Reset widget style"),false,()->{
            s.rgb=w.color; s.backgroundRgb=null; s.opacity=220; s.background=w.background; s.font=100; s.scale=100; s.blur=PrismConfig.DEFAULT_BLUR; cfg.changed();
        });
        palette(g,195,tr("文字颜色","Text color"),TEXT_COLORS,s.rgb,n->{s.rgb=n;cfg.changed();});
        int background=s.backgroundColor(w==PrismConfig.Widget.PLAYER?0x1A2033:0x131828);
        palette(g,235,tr("HUD 底色","HUD background"),BACK_COLORS,background,n->{s.backgroundRgb=n;cfg.changed();});
        float previewY=281;
        if (row==Row.MODULES) {
            button(g,RX+13,273,168,24,tr("动态彩虹","Dynamic rainbow"),cfg.rainbow,()->{cfg.rainbow=!cfg.rainbow;cfg.changed();});
            slider(g,RX+199,294,164,tr("彩虹速度","Rainbow speed"),1,10,cfg.rainbowSpeed,n->cfg.rainbowSpeed=n);
            previewY=307;
        } else if (row==Row.WATERMARK) {
            for (var mode:PrismConfig.WatermarkMode.values())
                button(g,RX+13+mode.ordinal()*172,273,166,24,tr(mode.zh,mode.en),cfg.watermarkMode==mode,()->{cfg.watermarkMode=mode;cfg.changed();});
            previewY=307;
        } else if (row==Row.PLAYER) {
            slider(g,RX+13,292,164,tr("触发距离（格）","Range (blocks)"),2,24,cfg.range,n->cfg.range=n);
            slider(g,RX+199,292,164,tr("名片圆角","Card corner radius"),0,14,cfg.radius,n->cfg.radius=n);
            button(g,RX+13,304,164,22,tr("名片阴影","Card shadow"),cfg.cardShadow,()->{cfg.cardShadow=!cfg.cardShadow;cfg.changed();});
            button(g,RX+199,304,164,22,tr("示例预览","Sample preview"),cfg.preview,()->{cfg.preview=!cfg.preview;cfg.changed();});
            previewY=332;
        }
        if (row!=Row.PLAYER || cfg.preview) preview(g,w,previewY,glass);
    }

    private void scaffoldDetails(GuiGraphics g) {
        boolean available=PracticeScaffold.available(minecraft);
        text(g,available?tr("仅限未开放局域网的单人世界。","Solo worlds only; LAN must be closed.")
                :tr("请先进入未开放局域网的单人世界。","Enter a solo world with LAN closed."),RX+13,95,.95f,cfg.theme.muted);
        for (var mode : PracticeScaffold.Mode.values()) {
            String name=mode==PracticeScaffold.Mode.BRIDGING?"Bridging":"Telly";
            button(g,RX+13+mode.ordinal()*172,118,166,25,name,cfg.scaffoldMode==mode,()->{cfg.scaffoldMode=mode;cfg.changed();});
        }
        slider(g,RX+13,181,336,tr("BPS（每秒尝试上限）","BPS (attempt rate)"),PracticeScaffold.MIN_BPS,PracticeScaffold.MAX_BPS,cfg.scaffoldBps,n->cfg.scaffoldBps=n);
        text(g,tr("Bridging：移动过边缘时放块。","Bridging: places blocks as you move across an edge."),RX+13,204,.93f,cfg.theme.muted);
        text(g,tr("Telly：从桥面起跳，在下降阶段补块。","Telly: jump from bridge height; places on descent."),RX+13,224,.93f,cfg.theme.muted);
        text(g,tr("主手持方块；仅第三人称模型转向。","Hold blocks in your main hand. Only the third-person model turns."),RX+13,244,.93f,cfg.theme.muted);
        if (available) {
            boolean active=PracticeScaffold.enabled(minecraft);
            button(g,RX+13,267,166,25,active?tr("关闭","Disable"):tr("启用","Enable"),active,()->flip(Row.SCAFFOLD));
        }
    }

    private void palette(GuiGraphics g,float y,String title,int[] colors,int selected,IntConsumer set) {
        text(g,title,RX+13,y,1f,cfg.theme.text);
        String hex=String.format(Locale.ROOT,"#%06X",selected);
        text(g,hex,RX+365-PrismFont.width(hex,.86f),y,.86f,cfg.theme.muted);
        for (int i=0;i<colors.length;i++) {
            int color=colors[i]; float x=RX+13+29.5f*i;
            Area a=new Area(x,y+14,26,15);
            box(g,a.x,a.y,a.w,a.h,4,Paint.tint(color==selected || a.hit(mx,my)?cfg.theme.accent:cfg.theme.line,255));
            box(g,a.x+2,a.y+2,a.w-4,a.h-4,3,Paint.tint(color,255));
            controls.add(new Control(a,()->set.accept(color),null));
        }
    }
    private void preview(GuiGraphics g,PrismConfig.Widget w,float y,boolean glass) {
        box(g,RX+10,y,RW-20,392-y,rad(7),Paint.tint(cfg.theme.surface,255));
        text(g,tr("实时预览","Live preview"),RX+17,y+5,.87f,cfg.theme.muted);
        g.enableScissor((int)Math.floor(ox+(RX+13)*scale),(int)Math.floor(oy+(y+16)*scale),
                (int)Math.ceil(ox+(RX+RW-13)*scale),(int)Math.ceil(oy+390*scale));
        PrismFont.weight(cfg.effectiveHudWeight());
        HudRenderer.preview(g,font,cfg,w,RX+17,y+18,RW-34,373-y,opacity*(cfg.style(w).enabled?1:.57f));
        PrismFont.weight(cfg.fontWeight);
        g.disableScissor();
    }
    private void button(GuiGraphics g,float x,float y,float w,float h,String label,boolean active,Runnable action) {
        Area a=new Area(x,y,w,h);
        int fill=Paint.mix(cfg.theme.surface,cfg.theme.accent,active?.24f:a.hit(mx,my)?.14f:.035f);
        box(g,x,y,w,h,rad(6),Paint.tint(fill,255));
        if(active) box(g,x+5,y+h-3,w-10,1.4f,.7f,Paint.tint(cfg.theme.accent,255));
        String text=fit(label,w-8,.96f);
        text(g,text,x+(w-PrismFont.width(text,.96f))/2,y+(h-8)*.5f,.96f,active?cfg.theme.text:cfg.theme.muted);
        controls.add(new Control(a,action,null));
    }
    private void slider(GuiGraphics g,float x,float y,float w,String label,int min,int max,int value,IntConsumer set) {
        sliders.add(new Slider(new Area(x-4,y-5,w+8,14),x,w,min,max,n->{set.accept(n);cfg.changed();}));
        String v=Integer.toString(value);
        text(g,fit(label,w-PrismFont.width(v,.9f)-14,.9f),x,y-15,.9f,cfg.theme.muted);
        text(g,v,x+w-PrismFont.width(v,.9f),y-15,.9f,cfg.theme.text);
        float at=w*(value-min)/(float)(max-min);
        box(g,x,y,w,3,1.5f,Paint.tint(cfg.theme.line,255));
        box(g,x,y,at,3,1.5f,Paint.tint(cfg.theme.accent,255));
        box(g,x+at-3,y-1.5f,6,6,3,Paint.tint(cfg.theme.accent,255));
    }
    private float rad(float r) { return Math.min(r,cfg.guiRadius); }
    private String tr(String zh,String en) { return cfg.tr(zh,en); }
    private String fit(String s,float w,float size) { return Paint.fit(font,s,w,size); }
    private void box(GuiGraphics g,float x,float y,float w,float h,float r,int color) { Paint.round(g,x,y,w,h,r,Paint.fade(color,opacity)); }
    private void text(GuiGraphics g,String s,float x,float y,float size,int rgb) { PrismFont.draw(g,s,x,y,size,Paint.fade(Paint.tint(rgb,255),opacity)); }
    private void bind(InputConstants.Key key) {
        PrismClient.OPEN.setKey(key); KeyMapping.resetMapping(); minecraft.options.save(); listening=false; blockCloseKey=true;
    }
    @Override public boolean keyPressed(int key,int scan,int modifiers) {
        if (listening) {
            if (key==GLFW.GLFW_KEY_ESCAPE) listening=false; else if(key!=GLFW.GLFW_KEY_UNKNOWN) bind(InputConstants.getKey(key,scan));
            return true;
        }
        if (PrismClient.OPEN.matches(key,scan)) { if(!blockCloseKey) onClose(); return true; }
        return super.keyPressed(key,scan,modifiers);
    }
    @Override public boolean mouseClicked(double x,double y,int button) {
        double xx=(x-ox)/scale, yy=(y-oy)/scale;
        if (button==GLFW.GLFW_MOUSE_BUTTON_LEFT) for (var s:sliders) if(s.area.hit(xx,yy)) {
            dragging=s; s.update(xx); return true;
        }
        for (var c:controls) if(c.area.hit(xx,yy)) {
            Runnable action=button==GLFW.GLFW_MOUSE_BUTTON_RIGHT?c.right:button==GLFW.GLFW_MOUSE_BUTTON_LEFT?c.left:null;
            if(action!=null) { action.run(); return true; }
        }
        return super.mouseClicked(x,y,button);
    }
    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy) {
        if(dragging!=null && button==GLFW.GLFW_MOUSE_BUTTON_LEFT) { dragging.update((x-ox)/scale); return true; }
        return super.mouseDragged(x,y,button,dx,dy);
    }
    @Override public boolean mouseReleased(double x,double y,int button) {
        if(dragging!=null && button==GLFW.GLFW_MOUSE_BUTTON_LEFT) { dragging=null; cfg.flush(); return true; }
        return super.mouseReleased(x,y,button);
    }
}
