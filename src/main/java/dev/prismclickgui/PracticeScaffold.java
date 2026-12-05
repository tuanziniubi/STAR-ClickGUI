package dev.prismclickgui;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.phys.Vec3;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid=PrismMod.ID, value=Dist.CLIENT)
public final class PracticeScaffold {
    private static ClientLevel session;
    enum Mode { BRIDGING, TELLY }
    static final int MIN_BPS=1, MAX_BPS=20;
    private static LocalPlayer owner;
    private static Mode lastMode;
    private static int deck, lastRate, credit;
    private static float modelYaw;
    private static long poseUntil;
    private static SavedPose savedPose;
    private static boolean poseLog;
    private static long lastPoseLogNanos;
    private static float targetYawValue, headOffset;
    private static long lastRenderNanos;
    private static final java.util.Random JITTER=new java.util.Random();

    private record SavedPose(Player player, float body, float bodyOld, float head, float headOld) {
        void restore() {
            player.yBodyRot=body; player.yBodyRotO=bodyOld;
            player.yHeadRot=head; player.yHeadRotO=headOld;
        }
    }

    /** Smallest absolute angle between two yaw values in degrees (0..180). */
    static double yawError(double a, double b) {
        double d=Math.abs(a-b)%360; if (d>180) d=360-d; return d;
    }
    /** Yaw (degrees) from eye toward the placed block, clamped to +/-90 deg of the look yaw so the body never flips. */
    static float targetYaw(Vec3 eye, Vec3 target, float lookYaw) {
        double raw=Mth.atan2(target.z-eye.z,target.x-eye.x)*180/Math.PI-90;
        double off=((raw-lookYaw)%360+540)%360-180;
        if (off>90) off=90; else if (off<-90) off=-90;
        return (float)(lookYaw+off);
    }
    /** Shortest signed difference a-b in (-180,180] degrees. */
    static double shortestArc(double a,double b) { return ((a-b)%360+540)%360-180; }
    /**
     * Frame-rate independent approach on the shortest arc. The model never spins the long way round,
     * so the third-person body turns smoothly instead of snapping.
     */
    static float smoothYaw(float current,float target,float dt) {
        double delta=shortestArc(target,current);
        double step=delta*(1f-Math.exp(-Math.min(.2,Math.max(0,dt))*22f));
        double v=current+step;
        return (float)((v%360+360)%360);
    }
    private static int runProbe(com.mojang.brigadier.context.CommandContext<net.minecraft.commands.CommandSourceStack> c, int seconds) {
        if (!start(Minecraft.getInstance())) return 0;
        var cfg=PrismClient.CONFIG;
        cfg.scaffoldBps=IntegerArgumentType.getInteger(c,"bps");
        cfg.changed();
        ScaffoldProbe.begin(cfg.scaffoldBps, seconds);
        return 1;
    }
    static boolean available(Minecraft mc) {
        var server=mc.getSingleplayerServer();
        return mc.level!=null && mc.player!=null && mc.player.isAlive() && !mc.player.isSpectator()
                && mc.isLocalServer() && server!=null && !server.isPublished();
    }
    static boolean enabled(Minecraft mc) {
        return session!=null && session==mc.level && owner==mc.player && available(mc);
    }
    static boolean start(Minecraft mc) {
        if (!available(mc)) return false;
        session=mc.level; owner=mc.player; lastMode=null; credit=0; poseUntil=0;
        modelYaw=targetYawValue=mc.player.getYRot(); headOffset=0; lastRenderNanos=0;
        return true;
    }
    static void stop() { restorePose(); session=null; owner=null; credit=0; poseUntil=0; }

    private static void restorePose() {
        if (savedPose!=null) { savedPose.restore(); savedPose=null; }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void beforePlayerRender(RenderPlayerEvent.Pre event) {
        var mc=Minecraft.getInstance();
        if (savedPose!=null || event.getEntity()!=mc.player || !enabled(mc)
                || mc.screen!=null || mc.options.getCameraType().isFirstPerson()
                || poseUntil-System.nanoTime()<=0) return;
        var player=event.getEntity();
        // Only the renderer receives this pose. Never set xRot, yRot or motion.
        savedPose=new SavedPose(player,player.yBodyRot,player.yBodyRotO,player.yHeadRot,player.yHeadRotO);
        if (poseLog) {
            long now=System.nanoTime();
            if (now-lastPoseLogNanos>200_000_000L) {
                lastPoseLogNanos=now;
                PrismMod.LOGGER.info("[pose] modelYaw={} target={} head={} playerYaw={} headYaw={} bodyBefore={} offset={}",
                        String.format(java.util.Locale.ROOT,"%.1f",modelYaw),String.format(java.util.Locale.ROOT,"%.1f",targetYawValue),
                        String.format(java.util.Locale.ROOT,"%.2f",headOffset),String.format(java.util.Locale.ROOT,"%.1f",player.getYRot()),
                        String.format(java.util.Locale.ROOT,"%.1f",player.yHeadRot),String.format(java.util.Locale.ROOT,"%.1f",player.yBodyRot),
                        String.format(java.util.Locale.ROOT,"%.1f",yawError(modelYaw,player.getYRot())));
            }
        }
        long now=System.nanoTime();
        float dt=lastRenderNanos==0?1f/60f:(now-lastRenderNanos)*1e-9f;
        lastRenderNanos=now;
        // Smoothed body turn plus a small, decaying head lead: only the renderer sees these values.
        modelYaw=smoothYaw(modelYaw,targetYawValue,dt);
        headOffset*=(float)Math.exp(-6f*Math.max(0f,dt));
        player.yBodyRot=player.yBodyRotO=modelYaw;
        player.yHeadRot=player.yHeadRotO=modelYaw+headOffset;
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void afterPlayerRender(RenderPlayerEvent.Post event) {
        if (savedPose!=null && savedPose.player()==event.getEntity()) restorePose();
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void afterRenderTick(TickEvent.RenderTickEvent event) {
        // A canceled player render has no Post event.
        if (event.phase==TickEvent.Phase.END) restorePose();
    }

    @SubscribeEvent public static void commands(RegisterClientCommandsEvent e) {
        var root = Commands.literal("scaffold");
        root.then(Commands.literal("off").executes(c -> { stop(); return 1; }));
        root.then(Commands.literal("poselog").executes(c -> { poseLog=!poseLog; return poseLog?1:0; }));
        root.then(Commands.literal("report").executes(c -> {
            var p=Minecraft.getInstance().player;
            if (p!=null) p.displayClientMessage(net.minecraft.network.chat.Component.literal(ScaffoldProbe.report()),false);
            return 1;
        }));
        var probeArg=Commands.argument("bps", IntegerArgumentType.integer(MIN_BPS,MAX_BPS));
        root.then(Commands.literal("probe").then(probeArg.executes(c -> runProbe(c,10))
            .then(Commands.argument("seconds", IntegerArgumentType.integer(3,60)).executes(c -> runProbe(c,IntegerArgumentType.getInteger(c,"seconds"))))));
        for (Mode mode : Mode.values()) {
            var name=mode.name().toLowerCase(java.util.Locale.ROOT);
            root.then(Commands.literal(name).then(Commands.argument("bps", IntegerArgumentType.integer(MIN_BPS,MAX_BPS)).executes(c -> {
                if (!start(Minecraft.getInstance())) return 0;
                var cfg=PrismClient.CONFIG;
                cfg.scaffoldMode=mode;
                cfg.scaffoldBps=IntegerArgumentType.getInteger(c,"bps");
                cfg.changed();
                return 1;
            })));
        }
        e.getDispatcher().register(root);
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e) {
        if(e.phase!=TickEvent.Phase.END || session==null) return;
        var mc=Minecraft.getInstance(); var p=mc.player;
        if(!enabled(mc)) { stop(); return; }
        var cfg=PrismClient.CONFIG;
        var mode=cfg.scaffoldMode;
        int rate=cfg.scaffoldBps;
        if (lastMode!=mode) { lastMode=mode; deck=p.blockPosition().getY()-1; credit=0; }
        if (lastRate!=rate) { lastRate=rate; credit=0; }
        if(mc.screen!=null || mc.isPaused() || !mc.isWindowActive() || mc.gameMode==null) { credit=0; return; }
        boolean telly=mode==Mode.TELLY;
        if (!telly && p.getDeltaMovement().horizontalDistanceSqr()<1e-5) return;
        credit=Math.min(20+rate-1, credit+rate);
        if(credit<20 || !(p.getMainHandItem().getItem() instanceof BlockItem)) return;
        if(telly && (p.onGround() || p.getDeltaMovement().y>0)) return;
        var feet=p.blockPosition(); var target=new BlockPos(feet.getX(),telly?deck:feet.getY()-1,feet.getZ());
        if(!session.getBlockState(target).isAir()) return;
        for(var side:Direction.values()) {
            var support=target.relative(side); var face=side.getOpposite();
            if(!session.getBlockState(support).isFaceSturdy(session,support,face)) continue;
            var hit=Vec3.atCenterOf(support).add(Vec3.atLowerCornerOf(face.getNormal()).scale(.5));
            var eye=p.getEyePosition(); if(eye.distanceTo(hit)>mc.gameMode.getPickRange()) continue;
            var ray=session.clip(new net.minecraft.world.level.ClipContext(eye,hit.subtract(Vec3.atLowerCornerOf(face.getNormal()).scale(.001)),net.minecraft.world.level.ClipContext.Block.OUTLINE,net.minecraft.world.level.ClipContext.Fluid.NONE,p));
            if(ray.getType()!=net.minecraft.world.phys.HitResult.Type.BLOCK || !ray.getBlockPos().equals(support) || ray.getDirection()!=face) continue;
            if (!enabled(mc)) { stop(); return; }
            credit-=20;
            // Third-person pose: face the block being placed (in front/below), not the support behind the player.
            float faceYaw=targetYaw(p.getEyePosition(),Vec3.atCenterOf(target),p.getYRot());
            ScaffoldProbe.attempt(target, yawError(faceYaw, p.yHeadRot));
            if(mc.gameMode.useItemOn(p,InteractionHand.MAIN_HAND,ray).consumesAction()) {
                p.swing(InteractionHand.MAIN_HAND);
                targetYawValue=faceYaw;
                // A few degrees of randomised head lead keeps repeated placements from being a pixel-identical snap.
                headOffset=Mth.clamp((float)(JITTER.nextGaussian()*2.2),-6f,6f);
                poseUntil=System.nanoTime()+320_000_000L;
            }
            return;
        }
    }
}