package dev.prismclickgui;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/** Opt-in, server-authored cosmetic poses. There is no client-to-server message. */
@Mod.EventBusSubscriber(modid=PrismMod.ID)
public final class PlacementPoseSync {
    private static final String PROTOCOL = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(PrismMod.ID, "placement_pose"), () -> PROTOCOL,
            NetworkRegistry.acceptMissingOr(PROTOCOL), NetworkRegistry.acceptMissingOr(PROTOCOL));
    private static final Map<ServerPlayer, Placement> PENDING = new HashMap<>();
    private record Placement(net.minecraft.server.level.ServerLevel level, BlockPos pos, BlockState state) {}

    static void register() {
        CHANNEL.messageBuilder(Pose.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Pose::encode).decoder(Pose::decode)
                .consumerMainThread((pose, context) -> PlacementPoseClient.receive(pose)).add();
    }

    record Pose(int entityId, UUID playerId, float yaw) {
        void encode(FriendlyByteBuf buf) { buf.writeVarInt(entityId); buf.writeUUID(playerId); buf.writeFloat(yaw); }
        static Pose decode(FriendlyByteBuf buf) { return new Pose(buf.readVarInt(), buf.readUUID(), buf.readFloat()); }
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void placed(BlockEvent.EntityPlaceEvent e) {
        if (!Boolean.getBoolean("starclickgui.placementPose") || !(e.getEntity() instanceof ServerPlayer player)
                || !player.server.isDedicatedServer() || e.getLevel()!=player.serverLevel()) return;
        PENDING.put(player, new Placement(player.serverLevel(),e.getPos().immutable(),e.getPlacedBlock()));
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || PENDING.isEmpty()) return;
        for (var entry : PENDING.entrySet()) {
            var placer=entry.getKey();
            var placement=entry.getValue();
            var level=placer.serverLevel();
            var pos=placement.pos();
            if (placer.server!=e.getServer() || placer.isRemoved() || level!=placement.level() || !level.hasChunkAt(pos)
                    || !level.getBlockState(pos).equals(placement.state()) || placement.state().isAir()) continue;
            double dx=pos.getX()+0.5-placer.getX(), dz=pos.getZ()+0.5-placer.getZ();
            float yaw=dx*dx+dz*dz < 0.01 ? placer.getYRot() : (float)Math.toDegrees(Math.atan2(-dx,dz));
            var pose=new Pose(placer.getId(),placer.getUUID(),Mth.wrapDegrees(yaw));
            for (var viewer : level.players()) {
                if (viewer.distanceToSqr(placer)>48*48 || !CHANNEL.isRemotePresent(viewer.connection.connection)) continue;
                CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer),pose);
            }
        }
        PENDING.clear();
    }
}
