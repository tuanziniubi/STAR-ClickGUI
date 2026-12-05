package dev.prismclickgui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Read-only estimates from client input and observed world changes. */
final class Activity {
    private record Candidate(Block block, BlockState before, long expires) {}
    private static final long SECOND=1_000_000_000L;
    private static final long HIDE_AFTER=1_200_000_000L;
    private static final ArrayDeque<Long> clicks=new ArrayDeque<>(), placements=new ArrayDeque<>();
    private static final Map<BlockPos,Candidate> pending=new HashMap<>();
    private static ClientLevel level;
    private static Player player;
    private static Vec3 last;
    private static long lastPlace, runId;
    private static int remaining, peak;
    record Bridge(int bps, int remaining, int peak, long run) {}
    private static double speed;
    private Activity() {}
    private static void sync(Minecraft mc) {
        if (level==mc.level && player==mc.player) return;
        level=mc.level; player=mc.player; last=null; speed=0; lastPlace=0; remaining=0; peak=0; runId++;
        pending.clear(); clicks.clear(); placements.clear();
    }
    static void click(Minecraft mc) { sync(mc); if (player!=null && mc.screen==null) clicks.addLast(System.nanoTime()); }
    static void observe(Minecraft mc, PlayerInteractEvent.RightClickBlock e) {
        sync(mc);
        if (level==null || player==null || mc.screen!=null || e.getEntity()!=player || e.getLevel()!=level) return;
        if (!(e.getItemStack().getItem() instanceof BlockItem item) || pending.size()>=32) return;
        var ctx=new BlockPlaceContext(player,e.getHand(),e.getItemStack(),e.getHitVec());
        if (!ctx.canPlace()) return;
        BlockPos pos=ctx.getClickedPos().immutable();
        pending.putIfAbsent(pos,new Candidate(item.getBlock(),level.getBlockState(pos),System.nanoTime()+750_000_000L));
    }
    static void tick(Minecraft mc) {
        sync(mc);
        if (level==null || player==null) return;
        long now=System.nanoTime();
        int oldRemaining=remaining;
        remaining=blockItems(player);
        pending.entrySet().removeIf(entry -> {
            var tryPlace=entry.getValue(); var state=level.getBlockState(entry.getKey());
            if (now>=tryPlace.expires) return true;
            if (state!=tryPlace.before && state.is(tryPlace.block)) {
                if (lastPlace==0 || now-lastPlace>=HIDE_AFTER) {
                    peak=Math.max(oldRemaining,remaining);
                    runId++;
                }
                placements.addLast(now); lastPlace=now; ScaffoldProbe.confirm(entry.getKey()); return true;
            }
            return false;
        });
        if (lastPlace!=0 && now-lastPlace<HIDE_AFTER) peak=Math.max(peak,remaining);
        var p=player.position();
        if (last!=null) {
            double step=Math.hypot(p.x-last.x,p.z-last.z);
            speed=step>4 ? 0 : speed*.58+step*20*.42;
            if (speed<.025) speed=0;
        }
        last=p;
        trim(clicks,now); trim(placements,now);
    }
    private static int trim(ArrayDeque<Long> samples,long now) {
        while (!samples.isEmpty() && now-samples.peekFirst()>=SECOND) samples.removeFirst();
        return samples.size();
    }
    static String label(PrismConfig cfg) {
        long now=System.nanoTime();
        String base=String.format(Locale.ROOT,"%d CPS   %d BPS   %s %.2f %s",trim(clicks,now),trim(placements,now),cfg.tr("移速","Speed"),speed,cfg.tr("格/秒","blocks/s"));
        var probe=ScaffoldProbe.active()?String.format(Locale.ROOT,"   | PROBE %.2f BPS %d/%d",ScaffoldProbe.liveMean(),ScaffoldProbe.liveConfirms(),ScaffoldProbe.liveAttempts()):ScaffoldProbe.last()==null?"":String.format(Locale.ROOT,"   | PROBE %.2f BPS %d/%d p95 %.0fms",ScaffoldProbe.last().activeMeanBps(),ScaffoldProbe.last().confirms(),ScaffoldProbe.last().attempts(),ScaffoldProbe.last().p95GapMs());
        return base+probe;
    }
    private static int blockItems(Player player) {
        int count=0;
        for (var stack : player.getInventory().items)
            if (stack.getItem() instanceof BlockItem) count+=stack.getCount();
        for (var stack : player.getInventory().offhand)
            if (stack.getItem() instanceof BlockItem) count+=stack.getCount();
        return count;
    }
    static Bridge bridge() {
        long now=System.nanoTime();
        if (lastPlace==0 || now-lastPlace>=HIDE_AFTER) return null;
        return new Bridge(trim(placements,now),remaining,peak,runId);
    }
}
