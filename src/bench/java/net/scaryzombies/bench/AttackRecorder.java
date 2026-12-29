package net.scaryzombies.bench;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = "scaryzombies_bench", dist = Dist.CLIENT)
public final class AttackRecorder {
    private static final Path PLAN = Path.of("dodge.txt");
    private static final double RANGE = 12.0;
    private static final int HESITATION = 10;

    private record Plan(String behaviour, int fastest, int slowest, int until) {
        private static final Plan NONE = new Plan("none", 0, 0, 0);

        static Plan read() {
            try {
                String[] words = Files.readString(PLAN).strip().split(" ");
                return words.length < 4 ? NONE : new Plan(words[0], Integer.parseInt(words[1]), Integer.parseInt(words[2]), Integer.parseInt(words[3]));
            } catch (IOException missing) {
                return NONE;
            }
        }
    }

    private final PrintWriter out = new PrintWriter(Files.newBufferedWriter(Path.of("attacks.csv")));
    private final Random random = new Random(1);
    private Set<Integer> swinging = Set.of();
    private Plan plan = Plan.NONE;
    private long tick;
    private long swingStart = Long.MIN_VALUE / 2;
    private int reaction;
    private boolean walked;
    private long clickAt = Long.MIN_VALUE / 2;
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
        List<Zombie> zombies = minecraft.level.getEntitiesOfClass(Zombie.class, player.getBoundingBox().inflate(RANGE), Zombie::isAlive);
        Set<Integer> swingingNow = zombies.stream().filter(zombie -> zombie.getCurrentSwing() != null).map(Zombie::getId).collect(Collectors.toSet());
        if (!swinging.containsAll(swingingNow) && dodging == null) {
            swingStart = tick;
            plan = Plan.read();
            reaction = plan.fastest + random.nextInt(plan.slowest - plan.fastest + 1);
        }
        swinging = swingingNow;
        if (dodging == null && tick % 20 == 0) {
            plan = Plan.read();
        }
        Zombie nearest = zombies.stream().min(Comparator.comparingDouble(player::distanceToSqr)).orElse(null);
        if (nearest != null) {
            out.println(tick + "," + gap(nearest.getBoundingBox(), player.getBoundingBox()) + "," + (tick - swingStart) + "," + player.hurtTime + "," + reaction);
            out.flush();
            if (plan.behaviour.startsWith("fight")) {
                fight(minecraft, player, nearest);
            }
        }
        dodge(minecraft);
        boolean walks = plan.behaviour.equals("turn");
        if (walks || walked) {
            minecraft.options.keyUp.setDown(walks && dodging == null);
        }
        walked = walks;
    }

    private void fight(Minecraft minecraft, LocalPlayer player, Zombie zombie) {
        player.lookAt(EntityAnchorArgument.Anchor.EYES, zombie.getBoundingBox().getCenter());
        if (minecraft.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof Zombie && player.getAttackStrengthScale(0.0F) >= 1.0F) {
            if (clickAt < tick - HESITATION) {
                clickAt = tick + random.nextInt(HESITATION);
            }
            if (tick >= clickAt) {
                KeyMapping.click(minecraft.options.keyAttack.getKey());
            }
        }
    }

    private void dodge(Minecraft minecraft) {
        long sinceSwing = tick - swingStart;
        if (sinceSwing == reaction) {
            dodging = switch (plan.behaviour) {
                case "back", "fight-back" -> minecraft.options.keyDown;
                case "side", "turn" -> minecraft.options.keyLeft;
                default -> null;
            };
        }
        if (dodging != null) {
            dodging.setDown(sinceSwing < plan.until);
            if (!dodging.isDown()) {
                dodging = null;
            }
        }
    }

    private static double gap(AABB a, AABB b) {
        double x = Math.max(0.0, Math.max(a.minX - b.maxX, b.minX - a.maxX));
        double z = Math.max(0.0, Math.max(a.minZ - b.maxZ, b.minZ - a.maxZ));
        return Math.hypot(x, z);
    }
}
