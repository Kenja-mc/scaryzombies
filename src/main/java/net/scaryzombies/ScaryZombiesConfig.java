package net.scaryzombies;

import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.ModConfigSpec.DoubleValue;
import net.neoforged.neoforge.common.ModConfigSpec.IntValue;

public final class ScaryZombiesConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    static {
        BUILDER.comment("How strong new zombies are. Zombies that already exist keep their values.").push("strength");
    }

    public static final DoubleValue HEALTH = BUILDER
            .comment("Health points. 2 points are one heart.")
            .defineInRange("health", 14.0, 1.0, 1024.0);
    public static final DoubleValue DAMAGE = BUILDER
            .comment("Damage of a hit on normal difficulty, before armor.")
            .defineInRange("damage", 3.0, 0.0, 2048.0);

    static {
        BUILDER.pop().comment("How zombies hit. They raise their arms first, and the hit only lands if you are still in reach when the arms come down.").push("attack");
    }

    public static final IntValue WINDUP_TICKS = BUILDER
            .comment("How long a zombie raises its arms before it hits. 20 ticks are one second.")
            .defineInRange("windupTicks", 12, 0, 60);
    public static final DoubleValue REACH = BUILDER
            .comment("How far a hit reaches, in blocks from the zombie's body to yours. The default matches the arms you see.")
            .defineInRange("reach", 0.7, 0.0, 4.0);
    public static final DoubleValue START_RANGE = BUILDER
            .comment("How close a zombie comes before it raises its arms, in blocks. The smaller it is compared to reach, the farther you must step to dodge. Never more than reach. A moving player is attacked from the full reach.")
            .defineInRange("startRange", 0.6, 0.0, 4.0);
    public static final IntValue MAX_LAG_TICKS = BUILDER
            .comment("Zombies account for the ping of a player, so you are judged by what you saw. This is the most they account for. 0 turns it off.")
            .defineInRange("maxLagTicks", 6, 0, 20);

    static {
        BUILDER.pop().comment("How far zombies see a player: sightRange, times the posture value, times every other value that applies.").push("sight");
    }

    public static final DoubleValue SIGHT_RANGE = BUILDER
            .comment("How many blocks away zombies see a player who walks in daylight. Zombies that already exist keep their value.")
            .defineInRange("sightRange", 35.0, 1.0, 128.0);
    public static final DoubleValue CRAWLING = multiplier("crawling", 0.1, "Player is crawling through a one-block gap.");
    public static final DoubleValue SNEAKING = multiplier("sneaking", 0.5, "Player is sneaking.");
    public static final DoubleValue STANDING = multiplier("standing", 1.0, "Player is standing or walking.");
    public static final DoubleValue SPRINTING = multiplier("sprinting", 2.0, "Player is sprinting, on land or in water.");
    public static final DoubleValue MOTIONLESS = multiplier("motionless", 0.6, "Player is not moving.");
    public static final DoubleValue NIGHT = multiplier("night", 0.85, "It is night, and the player is not standing in torchlight.");
    public static final DoubleValue RAIN = multiplier("rain", 0.75, "Rain is falling on the player.");
    public static final DoubleValue ZOMBIE_HEAD = multiplier("zombieHead", 0.5, "Player is wearing a zombie head.");

    static {
        BUILDER.pop().push("senses");
    }

    public static final DoubleValue SMELL_RANGE = BUILDER
            .comment("Within this many blocks a zombie always finds a player, even through walls. 0 turns smell off.")
            .defineInRange("smellRange", 3.0, 0.0, 32.0);
    public static final IntValue MEMORY_TICKS = BUILDER
            .comment("How long a zombie keeps chasing a player it can no longer see. After that it goes to where it last saw them.")
            .defineInRange("memoryTicks", 30, 0, 1200);
    public static final IntValue SEARCH_TICKS = BUILDER
            .comment("How long a zombie searches around a last-seen position or a noise before it gives up.")
            .defineInRange("searchTicks", 200, 0, 6000);
    public static final DoubleValue NOISE = multiplier("noise", 1.0,
            "Scales how far every noise carries. Per-noise ranges are in the data map scaryzombies:loudness.");

    static {
        BUILDER.pop().push("horde");
    }

    public static final DoubleValue CALL_RANGE = BUILDER
            .comment("A zombie that spots a player alerts other scary zombies within this many blocks. 0 turns calls off.")
            .defineInRange("callRange", 16.0, 0.0, 128.0);
    public static final DoubleValue GROUP_RANGE = BUILDER
            .comment("Idle zombies drift together with others within this many blocks. 0 makes them wander alone.")
            .defineInRange("groupRange", 24.0, 0.0, 64.0);

    static {
        BUILDER.pop().comment("Multiples of the zombie's movement_speed attribute. Read when a zombie loads.").push("speed");
    }

    public static final DoubleValue CHASE_SPEED = multiplier("chase", 1.0, "At 1.0 a zombie is slightly slower than a sprinting player.");
    public static final DoubleValue SEARCH_SPEED = multiplier("search", 0.85, "Going to a noise or a last-seen position.");
    public static final DoubleValue WANDER_SPEED = multiplier("wander", 0.6, "Idle wandering. 0.6 is close to a vanilla zombie.");

    static final ModConfigSpec SPEC = BUILDER.pop().build();

    private static DoubleValue multiplier(String key, double value, String comment) {
        return BUILDER.comment(comment).defineInRange(key, value, 0.0, 10.0);
    }

    private ScaryZombiesConfig() {
    }
}
