package net.scaryzombies.gametest;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.scaryzombies.ScaryZombiesConfig;
import net.scaryzombies.ScaryZombiesMod;
import net.scaryzombies.entity.ScaryZombie;
import net.scaryzombies.entity.ai.Senses;

/**
 * Each test has its own batch, so tests run one at a time: zombies would otherwise see the players of neighbouring tests.
 */
@GameTestHolder(ScaryZombiesMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ScaryZombieTests {
    private static final String ARENA = "arena";
    private static final int MIDDLE = 16;
    /** Height of the first free block. The arena floor is at relative height 1. */
    private static final int GROUND = 2;

    @GameTest(template = ARENA, batch = "sight")
    public static void sprintingIsSeenFromFartherThanWalkingAndSneaking(GameTestHelper helper) {
        ServerPlayer player = player(helper, 4, MIDDLE);
        ScaryZombie zombie = statue(helper, 44, MIDDLE);
        new Looks(helper, zombie, player)
                .check(false, "walking at 40 blocks", () -> walk(player))
                .check(true, "sprinting at 40 blocks", () -> player.setSprinting(true))
                .check(true, "walking at 30 blocks", () -> {
                    player.setSprinting(false);
                    move(helper, zombie, 34);
                })
                .check(false, "standing still at 30 blocks", () -> stand(player))
                .check(true, "sneaking at 14 blocks", () -> {
                    move(helper, zombie, 18);
                    player.setShiftKeyDown(true);
                    walk(player);
                })
                .check(false, "sneaking still at 14 blocks", () -> stand(player))
                .check(false, "sneaking at 14 blocks in a zombie head", () -> {
                    walk(player);
                    player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.ZOMBIE_HEAD));
                })
                .succeed();
    }

    @GameTest(template = ARENA, batch = "walls")
    public static void wallsBlockSightButGlassAndSmellGetThrough(GameTestHelper helper) {
        ServerPlayer player = player(helper, 4, MIDDLE);
        walk(player);
        ScaryZombie zombie = statue(helper, 14, MIDDLE);
        new Looks(helper, zombie, player)
                .check(false, "behind stone", () -> wall(helper, 6, Blocks.STONE))
                .check(true, "behind glass", () -> wall(helper, 6, Blocks.GLASS))
                .check(true, "behind a glass pane", () -> wall(helper, 6, Blocks.GLASS_PANE))
                .check(true, "3 blocks away behind stone", () -> {
                    wall(helper, 6, Blocks.STONE);
                    player.setShiftKeyDown(true);
                    move(helper, zombie, 7);
                })
                .succeed();
    }

    @GameTest(template = ARENA, batch = "creative")
    public static void creativePlayersAreIgnored(GameTestHelper helper) {
        ServerPlayer player = player(helper, 4, MIDDLE);
        player.setGameMode(GameType.CREATIVE);
        ScaryZombie zombie = zombie(helper, 8, MIDDLE);
        helper.runAfterDelay(80, () -> {
            helper.assertTrue(zombie.getTarget() == null, "Zombie targeted a creative player");
            succeed(helper, player);
        });
    }

    @GameTest(template = ARENA, batch = "riding", timeoutTicks = 200)
    public static void ridingZombiesSteerTheirMountToANoise(GameTestHelper helper) {
        ScaryZombie zombie = zombie(helper, 8, MIDDLE);
        zombie.startRiding(helper.spawn(EntityType.CHICKEN, new BlockPos(8, GROUND, MIDDLE)), true);
        Vec3 noise = helper.absoluteVec(new Vec3(24.5, GROUND, MIDDLE + 0.5));
        zombie.investigate(noise);
        helper.succeedWhen(() -> helper.assertTrue(zombie.isPassenger() && zombie.position().closerThan(noise, 5.0), "Mount did not go to the noise"));
    }

    @GameTest(template = ARENA, batch = "chase", timeoutTicks = 200)
    public static void chaseIsFasterThanVanillaAndSlowerThanSprinting(GameTestHelper helper) {
        ServerPlayer player = player(helper, 2, MIDDLE);
        walk(player);
        ScaryZombie zombie = zombie(helper, 34, MIDDLE);
        double[] startX = new double[1];
        long[] startTick = {-1};
        helper.onEachTick(() -> {
            double x = helper.relativeVec(zombie.position()).x;
            if (startTick[0] < 0 && x < 30) {
                startX[0] = x;
                startTick[0] = helper.getTick();
            } else if (startTick[0] >= 0 && x < 10) {
                double speed = (startX[0] - x) / (helper.getTick() - startTick[0]) * 20;
                report("chase speed: %.2f blocks/s", speed);
                helper.assertTrue(speed > 4.5 && speed < 5.6, "Chase speed was " + speed + " blocks/s");
                succeed(helper, player);
            }
        });
    }

    @GameTest(template = ARENA, batch = "attack", timeoutTicks = 200)
    public static void zombieReachesAndHurtsThePlayer(GameTestHelper helper) {
        ServerPlayer player = player(helper, 4, MIDDLE);
        zombie(helper, 16, MIDDLE);
        helper.onEachTick(() -> {
            if (player.getLastHurtByMob() instanceof ScaryZombie) {
                succeed(helper, player);
            }
        });
    }

    @GameTest(template = ARENA, batch = "walkaway", timeoutTicks = 400)
    public static void walkingAwayDoesNotSaveThePlayer(GameTestHelper helper) {
        ServerPlayer player = player(helper, 5, MIDDLE);
        zombie(helper, 5, MIDDLE + 8);
        double walkingSpeed = 4.317 / 20;
        int ticksPerPacket = 3;
        helper.onEachTick(() -> {
            if (player.getLastHurtByMob() instanceof ScaryZombie) {
                report("walking player hit after %.0f ticks", helper.getTick());
                succeed(helper, player);
                return;
            }
            if (helper.getTick() % ticksPerPacket != 0) {
                return;
            }
            double angle = helper.getTick() * walkingSpeed / 12;
            Vec3 next = helper.absoluteVec(new Vec3(17.5 - 12 * Math.cos(angle), GROUND, MIDDLE + 0.5 - 12 * Math.sin(angle)));
            player.setKnownMovement(next.subtract(player.position()));
            player.setPos(next);
        });
    }

    @GameTest(template = ARENA, batch = "pit", timeoutTicks = 200)
    public static void closeZombieGoesAroundLavaInsteadOfThroughIt(GameTestHelper helper) {
        for (int z = MIDDLE - 3; z <= MIDDLE + 3; z++) {
            helper.setBlock(10, GROUND - 1, z, Blocks.LAVA);
        }
        ServerPlayer player = player(helper, 9, MIDDLE);
        ScaryZombie zombie = zombie(helper, 12, MIDDLE);
        helper.onEachTick(() -> {
            helper.assertTrue(!zombie.isInLava(), "Zombie ran into the lava");
            if (player.getLastHurtByMob() == zombie) {
                succeed(helper, player);
            }
        });
    }

    @GameTest(template = ARENA, batch = "swim", timeoutTicks = 400)
    public static void zombieSwimsAfterThePlayer(GameTestHelper helper) {
        for (int x = 12; x <= 30; x++) {
            for (int z = 0; z < 32; z++) {
                for (int y = GROUND; y < GROUND + 3; y++) {
                    helper.setBlock(x, y, z, Blocks.WATER);
                }
            }
        }
        for (int z = 0; z < 32; z++) {
            for (int y = GROUND; y < GROUND + 3; y++) {
                helper.setBlock(11, y, z, Blocks.STONE);
                helper.setBlock(31, y, z, Blocks.STONE);
            }
        }
        ServerPlayer player = player(helper, 11, MIDDLE);
        player.setPos(helper.absoluteVec(new Vec3(11.5, GROUND + 3, MIDDLE + 0.5)));
        ScaryZombie zombie = zombie(helper, 31, MIDDLE);
        zombie.setPos(helper.absoluteVec(new Vec3(31.5, GROUND + 3, MIDDLE + 0.5)));
        walk(player);
        long[] entered = {-1};
        helper.onEachTick(() -> {
            double x = helper.relativeVec(zombie.position()).x;
            if (entered[0] < 0 && x < 28) {
                entered[0] = helper.getTick();
            } else if (entered[0] >= 0 && x < 16) {
                double speed = 12.0 / (helper.getTick() - entered[0]) * 20;
                report("swim speed: %.2f blocks/s", speed);
                helper.assertTrue(zombie.isInWater() && speed > 2.0, "Swim speed was " + speed + " blocks/s");
                succeed(helper, player);
            }
        });
    }

    @GameTest(template = ARENA, batch = "lost", timeoutTicks = 600)
    public static void lostPlayerIsSearchedForWhereLastSeenThenForgotten(GameTestHelper helper) {
        ServerPlayer player = player(helper, 24, MIDDLE);
        walk(player);
        ScaryZombie zombie = zombie(helper, 44, MIDDLE);
        Vec3 lastSeen = player.position();
        boolean[] seen = new boolean[3];
        helper.onEachTick(() -> {
            if (!seen[0] && zombie.getTarget() == player) {
                seen[0] = true;
                wall(helper, 8, Blocks.STONE);
                player.setPos(helper.absoluteVec(new Vec3(2.5, GROUND, MIDDLE + 0.5)));
                stand(player);
                player.setShiftKeyDown(true);
            } else if (seen[0] && !seen[1] && zombie.getTarget() == null) {
                helper.assertTrue(zombie.getLead() != null && zombie.getLead().closerThan(lastSeen, 0.5), "Lead is not the last-seen position");
                seen[1] = true;
            } else if (seen[1] && !seen[2] && zombie.position().closerThan(lastSeen, 2.5)) {
                seen[2] = true;
            } else if (seen[2] && zombie.getLead() == null) {
                helper.assertTrue(zombie.getTarget() == null, "Zombie found the player through a wall");
                succeed(helper, player);
            }
        });
    }

    /** A zombie that can no longer see its prey keeps chasing it for memoryTicks, not half of it. */
    @GameTest(template = ARENA, batch = "memory", timeoutTicks = 200)
    public static void chaseMemoryLastsTheConfiguredTicks(GameTestHelper helper) {
        ServerPlayer player = player(helper, 24, MIDDLE);
        walk(player);
        ScaryZombie zombie = zombie(helper, 44, MIDDLE);
        long[] seenAt = {-1};
        helper.onEachTick(() -> {
            if (seenAt[0] < 0 && zombie.getTarget() == player) {
                seenAt[0] = helper.getTick();
                wall(helper, 8, Blocks.STONE);
                player.setPos(helper.absoluteVec(new Vec3(2.5, GROUND, MIDDLE + 0.5)));
                stand(player);
                player.setShiftKeyDown(true);
            } else if (seenAt[0] >= 0 && zombie.getTarget() == null) {
                long chased = helper.getTick() - seenAt[0];
                report("memory: %.0f ticks", chased);
                helper.assertTrue(chased >= ScaryZombiesConfig.MEMORY_TICKS.get() - 5 && chased <= ScaryZombiesConfig.MEMORY_TICKS.get() + 10,
                        "Lost track after " + chased + " ticks");
                succeed(helper, player);
            }
        });
    }

    /** Searching around a lead lasts searchTicks, not half of it. */
    @GameTest(template = ARENA, batch = "search", timeoutTicks = 600)
    public static void searchLastsTheConfiguredTicks(GameTestHelper helper) {
        ScaryZombie zombie = zombie(helper, 20, MIDDLE);
        Vec3 lead = helper.absoluteVec(new Vec3(20.5, GROUND, MIDDLE + 0.5));
        long[] leadAt = {-1};
        helper.runAfterDelay(2, () -> zombie.investigate(lead));
        helper.onEachTick(() -> {
            if (leadAt[0] < 0 && zombie.getLead() != null) {
                leadAt[0] = helper.getTick();
            } else if (leadAt[0] >= 0 && zombie.getLead() == null) {
                long lasted = helper.getTick() - leadAt[0];
                report("search: %.0f ticks", lasted);
                helper.assertTrue(lasted >= ScaryZombiesConfig.SEARCH_TICKS.get() - 5 && lasted <= ScaryZombiesConfig.SEARCH_TICKS.get() + 40,
                        "Searched for " + lasted + " ticks");
                helper.succeed();
            }
        });
    }

    @GameTest(template = ARENA, batch = "snowball", timeoutTicks = 300)
    public static void snowballLuresZombies(GameTestHelper helper) {
        ServerPlayer player = player(helper, 2, MIDDLE);
        player.setShiftKeyDown(true);
        wall(helper, 6, Blocks.STONE);
        ScaryZombie zombie = zombie(helper, 30, 8);
        Vec3 landing = helper.absoluteVec(new Vec3(30.5, GROUND, 20.5));
        helper.runAfterDelay(10, () -> {
            Snowball snowball = new Snowball(helper.getLevel(), player);
            snowball.setPos(landing.add(0, 3, 0));
            helper.getLevel().addFreshEntity(snowball);
        });
        helper.onEachTick(() -> {
            if (zombie.position().closerThan(landing, 2.5)) {
                succeed(helper, player);
            }
        });
    }

    @GameTest(template = ARENA, batch = "footsteps")
    public static void onlySprintingFootstepsAndOpenLandingsMakeNoise(GameTestHelper helper) {
        ServerPlayer player = player(helper, 4, MIDDLE);
        wall(helper, 6, Blocks.STONE);
        ScaryZombie zombie = statue(helper, 11, MIDDLE);
        var step = GameEvent.STEP;
        var land = GameEvent.HIT_GROUND;

        player.gameEvent(step);
        helper.assertTrue(zombie.getLead() == null, "Heard walking");
        player.setShiftKeyDown(true);
        player.gameEvent(land);
        helper.assertTrue(zombie.getLead() == null, "Heard a sneaking landing");
        player.setShiftKeyDown(false);
        player.gameEvent(land);
        helper.assertTrue(zombie.getLead() != null, "Did not hear a jump landing");
        zombie.forgetLead();
        player.setSprinting(true);
        player.gameEvent(step);
        helper.assertTrue(zombie.getLead() != null, "Did not hear sprinting");
        zombie.forgetLead();
        zombie.gameEvent(step);
        zombie.gameEvent(land);
        helper.assertTrue(zombie.getLead() == null, "Heard its own footsteps");
        succeed(helper, player);
    }

    @GameTest(template = ARENA, batch = "wool")
    public static void woolSilencesStepsAndStopsNoise(GameTestHelper helper) {
        ServerPlayer player = player(helper, 4, MIDDLE);
        wall(helper, 6, Blocks.STONE);
        ScaryZombie zombie = statue(helper, 11, MIDDLE);
        player.setSprinting(true);

        for (Block floor : List.of(Blocks.RED_WOOL, Blocks.RED_CARPET)) {
            helper.getLevel().gameEvent(GameEvent.STEP, player.position(), GameEvent.Context.of(player, floor.defaultBlockState()));
            helper.assertTrue(zombie.getLead() == null, "Heard sprinting on " + floor);
        }
        player.gameEvent(GameEvent.STEP);
        helper.assertTrue(zombie.getLead() != null, "Did not hear sprinting through stone");
        zombie.forgetLead();

        wall(helper, 6, Blocks.RED_WOOL);
        player.gameEvent(GameEvent.STEP);
        helper.assertTrue(zombie.getLead() == null, "Heard sprinting through wool");
        succeed(helper, player);
    }

    @GameTest(template = ARENA, batch = "rain", skyAccess = true)
    public static void rainHidesPlayersInTheOpenButNotUnderARoof(GameTestHelper helper) {
        ServerPlayer player = player(helper, 4, MIDDLE);
        walk(player);
        ScaryZombie zombie = statue(helper, 34, MIDDLE);
        new Looks(helper, zombie, player)
                .check(true, "walking at 30 blocks in dry weather", () -> { })
                .check(false, "walking at 30 blocks in the rain", () -> helper.getLevel().setRainLevel(1.0F))
                .check(true, "walking at 30 blocks under a roof", () -> helper.setBlock(4, GROUND + 4, MIDDLE, Blocks.STONE))
                .succeed();
    }

    @GameTest(template = ARENA, batch = "strength")
    public static void configSetsStrengthOfNewZombiesOnly(GameTestHelper helper) {
        ScaryZombie before = statue(helper, 20, MIDDLE);
        CompoundTag saved = before.saveWithoutId(new CompoundTag());
        ScaryZombie changed;
        ScaryZombie loaded;
        try {
            ScaryZombiesConfig.HEALTH.set(40.0);
            ScaryZombiesConfig.DAMAGE.set(9.0);
            ScaryZombiesConfig.SIGHT_RANGE.set(12.0);
            changed = statue(helper, 24, MIDDLE);
            loaded = ScaryZombiesMod.SCARY_ZOMBIE.get().create(helper.getLevel());
            loaded.load(saved);
        } finally {
            ScaryZombiesConfig.HEALTH.set(ScaryZombiesConfig.HEALTH.getDefault());
            ScaryZombiesConfig.DAMAGE.set(ScaryZombiesConfig.DAMAGE.getDefault());
            ScaryZombiesConfig.SIGHT_RANGE.set(ScaryZombiesConfig.SIGHT_RANGE.getDefault());
        }
        assertStrength(helper, before, 14, 3, 35);
        assertStrength(helper, changed, 40, 9, 12);
        assertStrength(helper, loaded, 14, 3, 35);
        helper.succeed();
    }

    private static void assertStrength(GameTestHelper helper, ScaryZombie zombie, double health, double damage, double sight) {
        // The game adds a small random bonus to the sight of each spawned mob, so this checks the base values.
        helper.assertTrue(zombie.getHealth() == health && zombie.getMaxHealth() == health
                && zombie.getAttributeBaseValue(Attributes.ATTACK_DAMAGE) == damage
                && zombie.getAttributeBaseValue(Attributes.FOLLOW_RANGE) == sight, "Wrong strength: health " + zombie.getHealth()
                + ", damage " + zombie.getAttributeBaseValue(Attributes.ATTACK_DAMAGE) + ", sight " + zombie.getAttributeBaseValue(Attributes.FOLLOW_RANGE));
    }

    @GameTest(template = ARENA, batch = "two-players", timeoutTicks = 200)
    public static void zombieHuntsTheVisiblePlayerAndNotTheNearerHiddenOne(GameTestHelper helper) {
        ServerPlayer hidden = player(helper, 16, 4);
        ServerPlayer visible = player(helper, 4, MIDDLE);
        hidden.setShiftKeyDown(true);
        walk(visible);
        ScaryZombie zombie = zombie(helper, 30, MIDDLE);
        for (int z = 0; z < 10; z++) {
            for (int y = GROUND; y < GROUND + 4; y++) {
                helper.setBlock(19, y, z, Blocks.STONE);
            }
        }
        helper.onEachTick(() -> {
            helper.assertTrue(zombie.getTarget() != hidden, "Zombie targeted the hidden player");
            if (zombie.getTarget() == visible) {
                helper.getLevel().getServer().getPlayerList().remove(hidden);
                succeed(helper, visible);
            }
        });
    }

    @GameTest(template = ARENA, batch = "call", timeoutTicks = 300)
    public static void spottingAPlayerCallsTheHorde(GameTestHelper helper) {
        ServerPlayer player = player(helper, 4, MIDDLE);
        // The second zombie is boxed off from the player by a wall that it has to walk around.
        for (int z = 0; z <= 14; z++) {
            for (int y = GROUND; y < GROUND + 4; y++) {
                helper.setBlock(12, y, z, Blocks.STONE);
            }
        }
        zombie(helper, 16, MIDDLE);
        ScaryZombie called = zombie(helper, 16, 4);
        helper.assertTrue(!Senses.notices(called, player), "Second zombie can already sense the player");
        helper.onEachTick(() -> {
            if (called.getTarget() == player) {
                succeed(helper, player);
            }
        });
    }

    @GameTest(template = ARENA, batch = "airborne", timeoutTicks = 200)
    public static void zombieKnockedIntoTheAirStillFollowsItsLead(GameTestHelper helper) {
        ScaryZombie zombie = zombie(helper, 30, MIDDLE);
        zombie.setPos(zombie.position().add(0, 2, 0));
        Vec3 lead = helper.absoluteVec(new Vec3(14.5, GROUND, MIDDLE + 0.5));
        zombie.investigate(lead);
        helper.succeedWhen(() -> helper.assertTrue(zombie.position().closerThan(lead, 2.5), "Zombie did not go to its lead"));
    }

    @GameTest(template = ARENA, batch = "arrow")
    public static void arrowSlowsAndDrawsTheHordeWithoutRevealingTheShooter(GameTestHelper helper) {
        ServerPlayer player = player(helper, 2, MIDDLE);
        wall(helper, 6, Blocks.STONE);
        ScaryZombie victim = zombie(helper, 30, MIDDLE);
        ScaryZombie friend = zombie(helper, 30, 24);
        // A real arrow, because its impact is a noise of its own that must not replace the clue about the shooter.
        Arrow arrow = new Arrow(helper.getLevel(), player, new ItemStack(Items.ARROW), null);
        arrow.setPos(victim.getEyePosition().add(-2, 0, 0));
        arrow.shoot(1, 0, 0, 1.0F, 0);
        helper.getLevel().addFreshEntity(arrow);
        helper.onEachTick(() -> {
            if (!victim.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)) {
                return;
            }
            for (ScaryZombie zombie : new ScaryZombie[]{victim, friend}) {
                helper.assertTrue(player.position().equals(zombie.getLead()), "Zombie is not looking for the shooter");
                helper.assertTrue(zombie.getTarget() == null, "Zombie knows where the shooter is without seeing them");
            }
            succeed(helper, player);
        });
    }

    @GameTest(template = ARENA, batch = "fire")
    public static void fireIsHarmlessButLavaIsNot(GameTestHelper helper) {
        ScaryZombie zombie = statue(helper, 24, MIDDLE);
        var sources = helper.getLevel().damageSources();
        helper.assertTrue(!zombie.hurt(sources.onFire(), 4) && !zombie.hurt(sources.inFire(), 4), "Fire hurt the zombie");
        helper.assertTrue(zombie.hurt(sources.lava(), 4), "Lava did not hurt the zombie");
        helper.succeed();
    }

    @GameTest(template = ARENA, batch = "golem", timeoutTicks = 100)
    public static void zombieFightsBackAgainstOtherMobs(GameTestHelper helper) {
        ScaryZombie zombie = zombie(helper, 24, MIDDLE);
        var golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, new BlockPos(26, GROUND, MIDDLE));
        // Vanilla retaliation ignores a hit on the very first tick of a mob's life.
        helper.runAfterDelay(5, () -> zombie.hurt(helper.getLevel().damageSources().mobAttack(golem), 1.0F));
        helper.succeedWhen(() -> helper.assertTrue(zombie.getTarget() == golem, "Zombie did not retaliate"));
    }

    @GameTest(template = ARENA, batch = "horde", timeoutTicks = 4800)
    public static void idleZombiesGatherIntoAHorde(GameTestHelper helper) {
        // Vanilla only lets mobs wander near a player.
        ServerPlayer player = player(helper, 24, MIDDLE);
        player.setGameMode(GameType.CREATIVE);
        ScaryZombie first = zombie(helper, 16, 8);
        ScaryZombie second = zombie(helper, 32, 8);
        ScaryZombie third = zombie(helper, 24, 24);
        helper.onEachTick(() -> {
            if (first.closerThan(second, 7) && first.closerThan(third, 7)) {
                report("horde gathered after %.0f ticks", helper.getTick());
                succeed(helper, player);
            }
        });
    }

    @GameTest(template = ARENA, batch = "spawns")
    public static void naturalSpawnsAreSwappedAndNeverBabies(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        for (var key : List.of(Biomes.PLAINS, Biomes.DESERT, Biomes.MUSHROOM_FIELDS)) {
            var spawns = biomes.getOrThrow(key).getMobSettings().getMobs(MobCategory.MONSTER).unwrap();
            helper.assertTrue(spawns.stream().noneMatch(spawn -> spawn.type == EntityType.ZOMBIE), "Vanilla zombies still spawn in " + key);
            int weight = spawns.stream().filter(spawn -> spawn.type == ScaryZombiesMod.SCARY_ZOMBIE.get()).mapToInt(spawn -> spawn.getWeight().asInt()).sum();
            int expected = key == Biomes.PLAINS ? 95 : key == Biomes.DESERT ? 19 : 0;
            helper.assertTrue(weight == expected, "Weight in " + key + " is " + weight);
        }
        for (int i = 0; i < 200; i++) {
            ScaryZombie zombie = ScaryZombiesMod.SCARY_ZOMBIE.get().create(level);
            zombie.setPos(helper.absoluteVec(new Vec3(24, GROUND, 16)));
            zombie.finalizeSpawn(level, level.getCurrentDifficultyAt(zombie.blockPosition()), MobSpawnType.NATURAL, null);
            helper.assertTrue(!zombie.isBaby() && !zombie.isPassenger() && zombie.getBbHeight() > 1.9F, "Spawned a baby");
        }
        helper.succeed();
    }

    private static ServerPlayer player(GameTestHelper helper, int x, int z) {
        ServerLevel level = helper.getLevel();
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "survivor"), false);
        ServerPlayer player = new ServerPlayer(level.getServer(), level, cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        level.getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
        player.setGameMode(GameType.SURVIVAL);
        player.setPos(helper.absoluteVec(new Vec3(x + 0.5, GROUND, z + 0.5)));
        level.setDayTime(6000);
        return player;
    }

    private static void succeed(GameTestHelper helper, ServerPlayer player) {
        player.getServer().getPlayerList().remove(player);
        helper.succeed();
    }

    private static ScaryZombie zombie(GameTestHelper helper, int x, int z) {
        return helper.spawn(ScaryZombiesMod.SCARY_ZOMBIE.get(), new BlockPos(x, GROUND, z));
    }

    private static ScaryZombie statue(GameTestHelper helper, int x, int z) {
        ScaryZombie zombie = zombie(helper, x, z);
        zombie.setNoAi(true);
        return zombie;
    }

    private static void move(GameTestHelper helper, ScaryZombie zombie, int x) {
        zombie.setPos(helper.absoluteVec(new Vec3(x + 0.5, GROUND, MIDDLE + 0.5)));
    }

    private static void walk(ServerPlayer player) {
        player.setKnownMovement(new Vec3(0.2, 0, 0));
    }

    private static void stand(ServerPlayer player) {
        player.setKnownMovement(Vec3.ZERO);
    }

    private static void wall(GameTestHelper helper, int x, Block block) {
        for (int z = 0; z < 32; z++) {
            for (int y = GROUND; y < GROUND + 6; y++) {
                helper.setBlock(x, y, z, block);
            }
        }
    }

    /** Checks what a zombie notices in one situation after another. */
    private record Looks(GameTestHelper helper, ScaryZombie zombie, ServerPlayer player, GameTestSequence sequence) {
        Looks(GameTestHelper helper, ScaryZombie zombie, ServerPlayer player) {
            this(helper, zombie, player, helper.startSequence());
        }

        Looks check(boolean expected, String situation, Runnable setUp) {
            sequence.thenExecute(setUp).thenIdle(2).thenExecute(() -> helper.assertTrue(Senses.notices(zombie, player) == expected,
                    (expected ? "Did not notice" : "Noticed") + " a player " + situation));
            return this;
        }

        void succeed() {
            sequence.thenExecute(() -> {
                helper.getLevel().setRainLevel(0.0F);
                player.getServer().getPlayerList().remove(player);
            }).thenSucceed();
        }
    }


    private static void report(String format, double value) {
        LogUtils.getLogger().info("[scaryzombies] " + String.format(format, value));
    }
}
