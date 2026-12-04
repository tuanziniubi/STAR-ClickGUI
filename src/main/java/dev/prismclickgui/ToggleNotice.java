package dev.prismclickgui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import java.util.ArrayDeque;
import java.util.Iterator;

final class ToggleNotice {
    private record Entry(String label, boolean enabled, long start) {}
    private static final ArrayDeque<Entry> entries = new ArrayDeque<>();
    private static final long LIFETIME = 2_050_000_000L;
    private ToggleNotice() {}

    static void add(String label, boolean enabled, PrismConfig cfg) {
        if (!cfg.notifications) return;
        entries.removeIf(e -> e.label.equals(label));
        if (entries.size() >= 4) entries.removeFirst();
        entries.addLast(new Entry(label,enabled,System.nanoTime()));
    }
    static void clear() { entries.clear(); }
    static void render(GuiGraphics g, Font f, int w, int h, float unit, PrismConfig cfg) {
        if (!cfg.notifications || entries.isEmpty()) return;
        long now = System.nanoTime();
        entries.removeIf(e -> now-e.start >= LIFETIME);
        g.pose().pushPose();
        g.pose().translate(w-7*unit,h-12*unit,150);
        g.pose().scale(unit,unit,1);
        float bottom=0;
        for (Iterator<Entry> i=entries.descendingIterator();i.hasNext();) {
            Entry e=i.next(); long age=now-e.start;
            float in=ease(age/180_000_000f), out=ease((LIFETIME-age)/320_000_000f);
            float alpha=in*out;
            String message=Paint.fit(f,e.label+"  /  "+(e.enabled?cfg.tr("已开启","On"):cfg.tr("已关闭","Off")),w/unit*.56f,1f);
            float width=Paint.width(f,message,1f)+21, x=-width+(1-in)*10;
            Paint.round(g,x,bottom-24,width,22,6,Paint.fade(Paint.tint(cfg.theme.surface,248),alpha));
            Paint.round(g,x+7,bottom-17,3,8,1.5f,Paint.fade(Paint.tint(e.enabled?cfg.theme.accent:0xEF9BAF,255),alpha));
            Paint.text(g,f,message,x+14,bottom-18,1f,Paint.fade(Paint.tint(cfg.theme.text,255),alpha));
            bottom -= 27 * alpha;
        }
        g.pose().popPose();
    }
    private static float ease(float p) { p=Math.max(0f,Math.min(1f,p));return p*p*(3-2*p); }
}
