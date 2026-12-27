package net.scaryzombies.bench;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Test-only. "/bots 40" adds 40 players who sprint in circles, spread over the world. "/bots 0" removes them. */
@Mod("scaryzombies_bench")
public final class Bots {
    private static final int SPACING = 160;
    private static final int PER_ROW = 8;
    private static final double CIRCLE = 10.0;
    private static final double SPRINT = 5.612 / 20.0;
    private static final int TICKS_PER_STEP = 6;
    private static final PermissionCheck PERMISSION_CHECK = new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER);

    private record Bot(ServerPlayer player, EmbeddedChannel channel, Vec3 center) {
    }

    private final List<Bot> bots = new ArrayList<>();

    public Bots() {
        NeoForge.EVENT_BUS.addListener(RegisterCommandsEvent.class, event -> event.getDispatcher().register(Commands.literal("bots")
                .requires(Commands.hasPermission(PERMISSION_CHECK))
                .then(Commands.argument("amount", IntegerArgumentType.integer(0, 200)).executes(context -> {
                    MinecraftServer server = context.getSource().getServer();
                    bots.forEach(bot -> server.getPlayerList().remove(bot.player));
                    bots.clear();
                    int amount = IntegerArgumentType.getInteger(context, "amount");
                    for (int i = 0; i < amount; i++) {
                        bots.add(join(server, i));
                    }
                    return amount;
                }))));
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Pre.class, event -> bots.forEach(bot -> run(bot, event.getServer().getTickCount())));
    }

    private static Bot join(MinecraftServer server, int index) {
        ServerLevel level = server.overworld();
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "bot" + index), false);
        ServerPlayer player = new ServerPlayer(server, level, cookie.gameProfile(), cookie.clientInformation());
        BlockPos column = new BlockPos((index % PER_ROW + 1) * SPACING, 0, (index / PER_ROW - 2) * SPACING);
        level.getChunk(column);
        BlockPos place = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, column);
        Vec3 center = Vec3.atBottomCenterOf(place);
        player.setPos(center);
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        EmbeddedChannel channel = new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        player.snapTo(center, 0, 0);
        player.setGameMode(GameType.SURVIVAL);
        player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, MobEffectInstance.INFINITE_DURATION, 4));
        return new Bot(player, channel, center);
    }

    private static void run(Bot bot, int tick) {
        ServerPlayer player = bot.player;
        double angle = tick * SPRINT / CIRCLE;
        Vec3 next = bot.center.add(CIRCLE * Math.cos(angle), 0, CIRCLE * Math.sin(angle));
        player.setSprinting(true);
        player.setKnownMovement(next.subtract(player.position()));
        player.setPos(next);
        if (tick % TICKS_PER_STEP == 0) {
            player.gameEvent(GameEvent.STEP);
        }
        bot.channel.releaseOutbound();
    }
}
