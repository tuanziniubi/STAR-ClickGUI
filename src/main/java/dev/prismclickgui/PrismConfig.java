package dev.prismclickgui;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSyntaxException;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.EnumMap;
import java.util.concurrent.TimeUnit;

final class PrismConfig {
    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Logger LOG = LogUtils.getLogger();

    enum Widget {
        MODULES("功能列表", "Module List", 0xFFD6DE),
        STATS("帧率 / 延迟 / 坐标", "FPS / Ping / XYZ", 0xCDF5FF),
        PLAYER("玩家名片", "Player Card", 0x8EEAC1),
        WATERMARK("客户端水印", "Client Watermark", 0xA9BFFF),
        ACTIVITY("点击 / 移速", "CPS / Speed", 0xFFE0A5);
        final String zh, en;
        final int color;
        final int background=222;
        Widget(String zh, String en, int color) { this.zh = zh; this.en = en; this.color = color; }
    }

    enum Theme {
        DARK(0x171C2D,0x20283D,0x424B68,0xF2F4FF,0xBDC8E5,0xA9B4FF,0x4710192C),
        LIGHT(0xF3F6FF,0xE7ECFA,0xB6C3E0,0x17243E,0x465577,0x3554BF,0x261D3155);
        final int surface, inset, line, text, muted, accent, veil;
        Theme(int surface,int inset,int line,int text,int muted,int accent,int veil) {
            this.surface=surface; this.inset=inset; this.line=line; this.text=text; this.muted=muted; this.accent=accent; this.veil=veil;
        }
    }

    enum Weight { THIN, REGULAR, SEMIBOLD, BOLD }

    enum Motion {
        FADE("淡入", "Fade"), SCALE("缩放", "Scale"), SLIDE("滑入", "Slide"), NONE("关闭", "Off");
        final String zh, en;
        Motion(String zh, String en) { this.zh = zh; this.en = en; }
    }

    /** Watermark layout: compact top-left pill, or the full-screen centred STAR mark. */
    enum WatermarkMode {
        CORNER("左上角", "Top left"), CENTER("全屏", "Full screen");
        final String zh, en;
        WatermarkMode(String zh, String en) { this.zh = zh; this.en = en; }
    }

    static final class Style {
        boolean enabled = true;
        int rgb = 0xFFFFFF;
        int opacity = 220;
        int background = 222;
        Integer backgroundRgb;
        int backgroundColor(int fallback) { return backgroundRgb==null ? fallback : backgroundRgb; }
        int blur = DEFAULT_BLUR;
        int font = 100;
        int scale = 100;
        Style() {}
        Style(int rgb) { this.rgb = rgb; }
        int argb() { return opacity << 24 | rgb; }
    }

    boolean chinese = true;
    static final int MIN_HUD_SCALE = 100, DEFAULT_HUD_SCALE = 160, MAX_HUD_SCALE = 225;
    /** Default backdrop blur: the glass shader samples a gaussian kernel, so a non-zero default is a real gaussian blur. */
    static final int DEFAULT_BLUR = 45;
    int hudScale = DEFAULT_HUD_SCALE;
    int hudFont = 110;
    int guiRadius = 12;
    int guiBlur = 0;
    WatermarkMode watermarkMode = WatermarkMode.CORNER;
    boolean bridgePopup = true;
    PracticeScaffold.Mode scaffoldMode = PracticeScaffold.Mode.BRIDGING;
    int scaffoldBps = 8;
    boolean visibleHighlight = false;
    Theme theme = Theme.DARK;
    Weight fontWeight = Weight.REGULAR;
    Weight hudWeight;
    int hudShadow = 55;
    boolean rainbow;
    int rainbowSpeed = 5;
    Motion motion = Motion.FADE;
    boolean notifications = true;
    int range = 8;
    int radius = 8;
    boolean cardShadow = true;
    boolean preview = true;
    EnumMap<Widget, Style> styles = new EnumMap<>(Widget.class);
    private transient Path path;
    private transient long saveAt;

    void changed() { saveAt = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(220); }
    void autosave() { if (saveAt != 0 && System.nanoTime() - saveAt >= 0) save(); }
    void flush() { if (saveAt != 0) save(); }

    PrismConfig() { repair(); }
    String tr(String zh, String en) { return chinese ? zh : en; }
    String label(Widget widget) { return tr(widget.zh, widget.en); }
    Weight effectiveHudWeight() { return hudWeight==null ? fontWeight : hudWeight; }
    Style style(Widget widget) { return styles.get(widget); }
    static int clamp(int value, int min, int max) { return Math.max(min, Math.min(max, value)); }

    private void repair() {
        hudScale = clamp(hudScale, MIN_HUD_SCALE, MAX_HUD_SCALE);
        hudFont = clamp(hudFont, 70, 180);
        guiRadius = clamp(guiRadius, 0, 28);
        guiBlur = clamp(guiBlur, 0, 100);
        if (scaffoldMode==null) scaffoldMode=PracticeScaffold.Mode.BRIDGING;
        scaffoldBps=clamp(scaffoldBps,PracticeScaffold.MIN_BPS,PracticeScaffold.MAX_BPS);
        if (theme==null) theme=Theme.DARK;
        if (fontWeight==null) fontWeight=Weight.REGULAR;
        hudShadow=clamp(hudShadow,0,100);
        rainbowSpeed=clamp(rainbowSpeed,1,10);
        if (motion == null) motion = Motion.FADE;
        if (watermarkMode == null) watermarkMode = WatermarkMode.CORNER;
        range = clamp(range, 2, 24);
        radius = clamp(radius, 0, 14);
        if (styles == null) styles = new EnumMap<>(Widget.class);
        for (Widget widget : Widget.values()) {
            Style style = styles.computeIfAbsent(widget, key -> new Style(key.color));
            style.rgb &= 0xFFFFFF;
            if (style.backgroundRgb!=null) style.backgroundRgb &= 0xFFFFFF;
            style.font = clamp(style.font, 70, 180);
            style.scale = clamp(style.scale, 60, 180);
            style.opacity = clamp(style.opacity, 0, 255);
            style.background = clamp(style.background, 0, 255);
            style.blur = clamp(style.blur, 0, 100);
        }
    }

    static PrismConfig load(Path path) {
        PrismConfig config = null;
        try {
            if (Files.isRegularFile(path)) config = JSON.fromJson(Files.readString(path), PrismConfig.class);
        } catch (IOException | JsonSyntaxException e) {
            LOG.warn("Could not read Prism settings from {}", path, e);
        }
        if (config == null) config = new PrismConfig();
        config.path = path;
        config.repair();
        return config;
    }

    private void save() {
        saveAt = 0;
        Path temp = path.resolveSibling(path.getFileName() + ".tmp");
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(temp, JSON.toJson(this));
            try {
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            LOG.warn("Could not save Prism settings to {}", path, e);
        }
    }
}
