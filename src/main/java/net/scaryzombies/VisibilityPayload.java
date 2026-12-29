package net.scaryzombies;

import io.netty.buffer.ByteBuf;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.scaryzombies.entity.ai.Senses;

/**
 * Tells a client how visible its player is, for the visibility bar. The server decides, because its config may differ.
 *
 * @param percent 100 is a player who sprints in daylight
 */
public record VisibilityPayload(int percent) implements CustomPacketPayload {
    public static final Type<VisibilityPayload> TYPE = new Type<>(ScaryZombiesMod.id("visibility"));
    static final StreamCodec<ByteBuf, VisibilityPayload> CODEC = ByteBufCodecs.VAR_INT.map(VisibilityPayload::new, VisibilityPayload::percent);
    private static final int SEND_INTERVAL = 4;

    // Only the server thread uses this. A respawned player is a new object, so it gets a fresh value.
    private static final Map<ServerPlayer, Integer> LAST_SENT = new WeakHashMap<>();

    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % SEND_INTERVAL != 0 || !player.connection.hasChannel(TYPE)) {
            return;
        }
        double most = Math.max(ScaryZombiesConfig.SPRINTING.get(), ScaryZombiesConfig.STANDING.get());
        int percent = most == 0.0 ? 0 : (int) Math.round(Math.min(1.0, Senses.visibility(player, player) / most) * 100.0);
        Integer last = LAST_SENT.put(player, percent);
        if (last == null || last != percent) {
            PacketDistributor.sendToPlayer(player, new VisibilityPayload(percent));
        }
    }

    @Override
    public Type<VisibilityPayload> type() {
        return TYPE;
    }
}
