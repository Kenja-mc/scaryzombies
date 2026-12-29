package net.scaryzombies.bench;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = "scaryzombies_bench", dist = Dist.CLIENT)
public final class AttackRecorder {
    private static final Path DODGE = Path.of("dodge.txt");
    private static final int REACTION_TICKS = 5;
    private static final int DODGE_TICKS = 12;
    private static final double RANGE = 12.0;

    private final PrintWriter out = new PrintWriter(Files.newBufferedWriter(Path.of("attacks.csv")));
    private long tick;
    private boolean wasSwinging;
    private long swingStart = Long.MIN_VALUE / 2;
    private KeyMapping dodging;

    public AttackRecorder() throws IOException {
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> onTick(Minecraft.getInstance()));
    }

    private void onTick(Minecraft minecraft) {
        LocalPlayer player = minecraft.player;
        if (player == null) {
            return;
        }
        tick++;
        Zombie zombie = minecraft.level.getEntitiesOfClass(Zombie.class, player.getBoundingBox().inflate(RANGE)).stream()
                .min(Comparator.comparingDouble(player::distanceToSqr)).orElse(null);
        boolean swinging = zombie != null && zombie.getCurrentSwing() != null;
        if (swinging && !wasSwinging) {
            swingStart = tick;
        }
        wasSwinging = swinging;
        if (zombie != null) {
            out.println(tick + "," + gap(zombie.getBoundingBox(), player.getBoundingBox()) + "," + (tick - swingStart) + "," + player.hurtTime);
            out.flush();
        }
        dodge(minecraft);
    }

    private void dodge(Minecraft minecraft) {
        long sinceSwing = tick - swingStart;
        if (sinceSwing == REACTION_TICKS) {
            dodging = switch (read(DODGE)) {
                case "back" -> minecraft.options.keyDown;
                case "side" -> minecraft.options.keyLeft;
                default -> null;
            };
        }
        if (dodging != null) {
            dodging.setDown(sinceSwing < REACTION_TICKS + DODGE_TICKS);
            if (!dodging.isDown()) {
                dodging = null;
            }
        }
    }

    private static String read(Path file) {
        try {
            return Files.readString(file).strip();
        } catch (IOException missing) {
            return "";
        }
    }

    private static double gap(AABB a, AABB b) {
        double x = Math.max(0.0, Math.max(a.minX - b.maxX, b.minX - a.maxX));
        double z = Math.max(0.0, Math.max(a.minZ - b.maxZ, b.minZ - a.maxZ));
        return Math.hypot(x, z);
    }
}
