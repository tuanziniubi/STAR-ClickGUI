package dev.prismclickgui;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * Solo-practice measurement probe. Each placement attempt is recorded with its target
 * position; when the world confirms that position (via Activity), the sample is closed
 * with the real confirm timestamp. Reports true mean BPS, inter-confirm jitter, confirm
 * ratio and the mean |bodyYaw - placement yaw| error for third-person pose verification.
 * Client-only; reads the world, never writes it.
 */
@Mod.EventBusSubscriber(modid=PrismMod.ID, value=Dist.CLIENT)
public final class ScaffoldProbe {
    public record Result(int targetBps, int attempts, int confirms, double seconds, double meanBps,
                         double activeSeconds, double activeMeanBps, double peakWindowBps,
                         double p50GapMs, double p95GapMs, double confirmRatio,
                         int yawCount, double meanYawErrorDeg, double maxYawErrorDeg) {}
    private record Sample(long attemptNanos, BlockPos pos, double yawErrorDeg) {}
    private static final ArrayDeque<Sample> open=new ArrayDeque<>();
    private static final List<double[]> closed=new ArrayList<>(); // {attemptNanos, confirmNanos, yawErrorDeg}
    private static boolean active;
    private static long startedNanos, durationNanos=10_000_000_000L, lastTickNanos, activeNanos, runStartNanos;
    private static boolean moving;
    private static double peakWindowBps;
    private static final ArrayDeque<Long> confirmsAt=new ArrayDeque<>();
    private static int targetBps, yawCount;
    private static double yawErrSum, yawErrMax;
    private static Result last;

    static boolean active() { return active; }
    static Result last() { return last; }
    /** Mean confirmed BPS over the elapsed probe time so far. */
    static double liveMean() {
        if (!active) return 0;
        double sec=(System.nanoTime()-startedNanos)/1e9;
        return sec>0.5 ? closed.size()/sec : 0;
    }
    static int liveAttempts() { return closed.size()+open.size(); }
    static int liveConfirms() { return closed.size(); }

    static void begin(int bps, int seconds) {
        durationNanos=seconds*1_000_000_000L;
        active=true; open.clear(); closed.clear(); confirmsAt.clear(); startedNanos=System.nanoTime(); lastTickNanos=0; activeNanos=0; moving=false; peakWindowBps=0;
        targetBps=bps; yawCount=0; yawErrSum=0; yawErrMax=0; last=null;
    }
    static void end() {
        if (!active) return;
        active=false;
        double seconds=(System.nanoTime()-startedNanos)/1e9;
        int attempts=closed.size()+open.size();
        int confirms=0;
        List<Long> gaps=new ArrayList<>();
        Long prev=null;
        double yawSum=0; int yawN=0; double yawMax=0;
        for (double[] s : closed) {
            confirms++;
            if (prev!=null) gaps.add((long)s[1]-prev);
            prev=(long)s[1];
            if (!Double.isNaN(s[2])) { yawSum+=s[2]; yawN++; yawMax=Math.max(yawMax,s[2]); }
        }
        gaps.sort(Long::compareTo);
        double activeSec=activeNanos/1e9;
        last=new Result(targetBps,attempts,confirms,seconds,seconds>0?confirms/seconds:0,activeSec,activeSec>0?confirms/activeSec:0,peakWindowBps,pct(gaps,50),pct(gaps,95),
                attempts>0?(double)confirms/attempts:0,yawN,yawN>0?yawSum/yawN:0,yawMax);
    }
    private static double pct(List<Long> sorted,int p) {
        if (sorted.isEmpty()) return 0;
        int idx=(int)Math.min(sorted.size()-1,Math.round((p/100.0)*(sorted.size()-1)));
        return sorted.get(idx)/1e6;
    }

    /** Called by PracticeScaffold immediately before useItemOn. yawErrorDeg may be NaN if unknown. */
    static void attempt(BlockPos pos, double yawErrorDeg) {
        if (!active) return;
        open.addLast(new Sample(System.nanoTime(),pos.immutable(),yawErrorDeg));
        if (!Double.isNaN(yawErrorDeg)) { yawErrSum+=Math.abs(yawErrorDeg); yawErrMax=Math.max(yawErrMax,Math.abs(yawErrorDeg)); yawCount++; }
    }
    /** Called by Activity when the block at pos becomes the expected placed block. */
    static void confirm(BlockPos pos) {
        if (!active) return;
        long now=System.nanoTime();
        for (var it=open.iterator(); it.hasNext();) {
            var s=it.next();
            if (s.pos().equals(pos)) {
                closed.add(new double[]{s.attemptNanos(),now,s.yawErrorDeg()}); it.remove();
                confirmsAt.addLast(now);
                while (!confirmsAt.isEmpty() && now-confirmsAt.peekFirst()>1_000_000_000L) confirmsAt.removeFirst();
                peakWindowBps=Math.max(peakWindowBps,confirmsAt.size());
                return;
            }
        }
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase!=TickEvent.Phase.END || !active) return;
        var mc=Minecraft.getInstance();
        if (!PracticeScaffold.enabled(mc)) { end(); return; }
        long now=System.nanoTime();
        boolean isMoving=mc.player!=null && mc.player.getDeltaMovement().horizontalDistanceSqr()>=1e-5;
        if (lastTickNanos!=0 && moving && isMoving) activeNanos+=now-lastTickNanos;
        moving=isMoving; lastTickNanos=now;
        if (now-startedNanos>durationNanos) end();
    }
    static String report() {
        if (active) return String.format(java.util.Locale.ROOT,"probe running: target %d | attempts %d | confirms %d | live %.2f BPS",targetBps,liveAttempts(),liveConfirms(),liveMean());
        if (last==null) return "no probe";
        var r=last;
        return String.format(java.util.Locale.ROOT,
            "target %d | attempts %d | confirms %d | wall %.1fs mean %.2f BPS | moving %.1fs mean %.2f BPS peak %.0f | gap p50 %.0f ms p95 %.0f ms | confirm %.0f%% | yaw n=%d mean %.1f\u00b0 max %.1f\u00b0",
            r.targetBps(),r.attempts(),r.confirms(),r.seconds(),r.meanBps(),r.activeSeconds(),r.activeMeanBps(),r.peakWindowBps(),r.p50GapMs(),r.p95GapMs(),r.confirmRatio()*100,r.yawCount(),r.meanYawErrorDeg(),r.maxYawErrorDeg());
    }
}