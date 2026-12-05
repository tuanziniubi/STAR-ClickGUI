package dev.prismclickgui;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid=PrismMod.ID, value=Dist.CLIENT)
public final class PlacementPoseClient {
    private static ClientLevel level;
    private static final Map<Player, TimedPose> poses=new HashMap<>();
    private static final Map<Player, SavedPose> saved=new HashMap<>();
    private record TimedPose(float yaw,long expires) {}
    private record SavedPose(float body,float bodyOld,float head,float headOld) {
        void restore(Player p) { p.yBodyRot=body; p.yBodyRotO=bodyOld; p.yHeadRot=head; p.yHeadRotO=headOld; }
    }

    static void receive(PlacementPoseSync.Pose pose) {
        var mc=Minecraft.getInstance();
        syncLevel(mc.level);
        if (level==null || !Float.isFinite(pose.yaw()) || !(level.getEntity(pose.entityId()) instanceof Player p)
                || !p.getUUID().equals(pose.playerId())) return;
        poses.put(p,new TimedPose(pose.yaw(),System.nanoTime()+350_000_000L));
    }

    private static void syncLevel(ClientLevel current) {
        if (level!=current) { restoreAll(); poses.clear(); level=current; }
    }

    private static void restoreAll() { saved.forEach((p,pose) -> pose.restore(p)); saved.clear(); }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void before(RenderPlayerEvent.Pre e) {
        var mc=Minecraft.getInstance();
        var p=e.getEntity();
        if (mc.screen!=null || level!=mc.level || saved.containsKey(p)
                || (p==mc.player && mc.options.getCameraType().isFirstPerson())) return;
        var pose=poses.get(p);
        if (pose==null || pose.expires()-System.nanoTime()<=0) return;
        saved.put(p,new SavedPose(p.yBodyRot,p.yBodyRotO,p.yHeadRot,p.yHeadRotO));
        p.yBodyRot=p.yBodyRotO=p.yHeadRot=p.yHeadRotO=pose.yaw();
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void after(RenderPlayerEvent.Post e) {
        var p=e.getEntity();
        var pose=saved.remove(p);
        if (pose!=null) pose.restore(p);
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void renderTick(TickEvent.RenderTickEvent e) {
        if (e.phase==TickEvent.Phase.END) restoreAll();
    }

    @SubscribeEvent
    public static void clientTick(TickEvent.ClientTickEvent e) {
        if (e.phase!=TickEvent.Phase.END) return;
        syncLevel(Minecraft.getInstance().level);
        if (!poses.isEmpty()) {
            long now=System.nanoTime();
            poses.entrySet().removeIf(entry -> entry.getKey().isRemoved() || entry.getValue().expires()-now<=0);
        }
    }
}
