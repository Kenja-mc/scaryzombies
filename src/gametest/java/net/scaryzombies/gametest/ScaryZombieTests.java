package net.scaryzombies.gametest;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.MapCodec;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInstance;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.random.Weighted;
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.saveddata.WeatherData;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.scaryzombies.ScaryZombiesConfig;
import net.scaryzombies.ScaryZombiesMod;
import net.scaryzombies.entity.ScaryZombie;
import net.scaryzombies.entity.ai.Senses;

/**
 * Each test has its own batch, so tests run one at a time: zombies would otherwise see the players of neighbouring tests.
 */
@EventBusSubscriber(modid = ScaryZombiesMod.MOD_ID)
public final class ScaryZombieTests {
    private static final String ARENA = "arena";
    private static final int MIDDLE = 16;
    /** Height of the first free block. The arena floor is at relative height 0. */
    private static final int GROUND = 1;

    @SubscribeEvent
    private static void registerTests(RegisterGameTestsEvent event) {
        register(event, "sprinting_is_seen_from_farther_than_walking_and_sneaking", ScaryZombieTests::sprintingIsSeenFromFartherThanWalkingAndSneaking, 100, false);
        register(event, "walls_block_sight_but_glass_and_smell_get_through", ScaryZombieTests::wallsBlockSightButGlassAndSmellGetThrough, 100, false);
        register(event, "creative_players_are_ignored", ScaryZombieTests::creativePlayersAreIgnored, 100, false);
        register(event, "riding_zombies_steer_their_mount_to_a_noise", ScaryZombieTests::ridingZombiesSteerTheirMountToANoise, 200, false);
        register(event, "chase_is_faster_than_vanilla_and_slower_than_sprinting", ScaryZombieTests::chaseIsFasterThanVanillaAndSlowerThanSprinting, 200, false);
        register(event, "zombie_reaches_and_hurts_the_player", ScaryZombieTests::zombieReachesAndHurtsThePlayer, 200, false);
        register(event, "walking_away_does_not_save_the_player", ScaryZombieTests::walkingAwayDoesNotSaveThePlayer, 400, false);
        register(event, "close_zombie_goes_around_lava_instead_of_through_it", ScaryZombieTests::closeZombieGoesAroundLavaInsteadOfThroughIt, 200, false);
        register(event, "zombie_swims_after_the_player", ScaryZombieTests::zombieSwimsAfterThePlayer, 400, false);
        register(event, "lost_player_is_searched_for_where_last_seen_then_forgotten", ScaryZombieTests::lostPlayerIsSearchedForWhereLastSeenThenForgotten, 600, false);
        register(event, "chase_memory_lasts_the_configured_ticks", ScaryZombieTests::chaseMemoryLastsTheConfiguredTicks, 200, false);
        register(event, "search_lasts_the_configured_ticks", ScaryZombieTests::searchLastsTheConfiguredTicks, 600, false);
        register(event, "snowball_lures_zombies", ScaryZombieTests::snowballLuresZombies, 300, false);
        register(event, "only_sprinting_footsteps_and_open_landings_make_noise", ScaryZombieTests::onlySprintingFootstepsAndOpenLandingsMakeNoise, 100, false);
        register(event, "wool_silences_steps_and_stops_noise", ScaryZombieTests::woolSilencesStepsAndStopsNoise, 100, false);
        register(event, "rain_hides_players_in_the_open_but_not_under_a_roof", ScaryZombieTests::rainHidesPlayersInTheOpenButNotUnderARoof, 100, true);
        register(event, "config_sets_strength_of_new_zombies_only", ScaryZombieTests::configSetsStrengthOfNewZombiesOnly, 100, false);
        register(event, "zombie_hunts_the_visible_player_and_not_the_nearer_hidden_one", ScaryZombieTests::zombieHuntsTheVisiblePlayerAndNotTheNearerHiddenOne, 200, false);
        register(event, "spotting_a_player_calls_the_horde", ScaryZombieTests::spottingAPlayerCallsTheHorde, 300, false);
        register(event, "zombie_knocked_into_the_air_still_follows_its_lead", ScaryZombieTests::zombieKnockedIntoTheAirStillFollowsItsLead, 200, false);
        register(event, "arrow_slows_and_draws_the_horde_without_revealing_the_shooter", ScaryZombieTests::arrowSlowsAndDrawsTheHordeWithoutRevealingTheShooter, 100, false);
        register(event, "fire_is_harmless_but_lava_is_not", ScaryZombieTests::fireIsHarmlessButLavaIsNot, 100, false);
        register(event, "zombie_fights_back_against_other_mobs", ScaryZombieTests::zombieFightsBackAgainstOtherMobs, 100, false);
        register(event, "idle_zombies_gather_into_a_horde", ScaryZombieTests::idleZombiesGatherIntoAHorde, 4800, false);
        register(event, "natural_spawns_are_swapped_and_never_babies", ScaryZombieTests::naturalSpawnsAreSwappedAndNeverBabies, 100, false);
    }

    /** Each test gets its own environment, which is its own batch, so they never run at the same time. */
    private static void register(RegisterGameTestsEvent event, String name, Consumer<GameTestHelper> body, int timeoutTicks, boolean skyAccess) {
        Holder<TestEnvironmentDefinition<?>> environment = event.registerEnvironment(ScaryZombiesMod.id(name));
        TestData<Holder<TestEnvironmentDefinition<?>>> data = new TestData<>(environment, Level.OVERWORLD, ScaryZombiesMod.id(ARENA),
                timeoutTicks, 0, true, Rotation.NONE, false, 1, 1, skyAccess, 0);
        event.registerTest(ScaryZombiesMod.id(name), new FunctionInstance(data, body));
    }

    /** A game test whose body is a Java method. */
    private static final class FunctionInstance extends GameTestInstance {
        private static final MapCodec<FunctionInstance> CODEC = TestData.CODEC.xmap(
                data -> new FunctionInstance(data, helper -> { }), FunctionInstance::info);
        private final Consumer<GameTestHelper> body;

        FunctionInstance(TestData<Holder<TestEnvironmentDefinition<?>>> data, Consumer<GameTestHelper> body) {
            super(data);
            this.body = body;
        }

        @Override
        public void run(GameTestHelper helper) {
            body.accept(helper);
        }

        @Override
        public MapCodec<FunctionInstance> codec() {
            return CODEC;
        }

        @Override
        protected MutableComponent typeDescription() {
            return Component.literal("ScaryZombies test");
        }
    }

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

    public static void creativePlayersAreIgnored(GameTestHelper helper) {
        ServerPlayer player = player(helper, 4, MIDDLE);
        player.setGameMode(GameType.CREATIVE);
        ScaryZombie zombie = zombie(helper, 8, MIDDLE);
        helper.runAfterDelay(80, () -> {
            helper.assertTrue(zombie.getTarget() == null, "Zombie targeted a creative player");
            succeed(helper, player);
        });
    }

    public static void ridingZombiesSteerTheirMountToANoise(GameTestHelper helper) {
        ScaryZombie zombie = zombie(helper, 8, MIDDLE);
        zombie.startRiding(helper.spawn(EntityTypes.CHICKEN, new BlockPos(8, GROUND, MIDDLE)));
        Vec3 noise = helper.absoluteVec(new Vec3(24.5, GROUND, MIDDLE + 0.5));
        zombie.investigate(noise);
        helper.succeedWhen(() -> helper.assertTrue(zombie.isPassenger() && zombie.position().closerThan(noise, 5.0), "Mount did not go to the noise"));
    }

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

    public static void zombieReachesAndHurtsThePlayer(GameTestHelper helper) {
        ServerPlayer player = player(helper, 4, MIDDLE);
        zombie(helper, 16, MIDDLE);
        helper.onEachTick(() -> {
            if (player.getLastHurtByMob() instanceof ScaryZombie) {
                succeed(helper, player);
            }
        });
    }

    public static void walkingAwayDoesNotSaveThePlayer(GameTestHelper helper) {
        ServerPlayer player = player(helper, 5, MIDDLE);
        zombie(helper, 2, MIDDLE);
        double walkingSpeed = 4.317 / 20;
        helper.onEachTick(() -> {
            if (player.getLastHurtByMob() instanceof ScaryZombie) {
                report("walking player hit after %.0f ticks", helper.getTick());
                succeed(helper, player);
                return;
            }
            // Walks in a wide circle, as the arena is too short for a straight line.
            double angle = helper.getTick() * walkingSpeed / 12;
            Vec3 next = helper.absoluteVec(new Vec3(17.5 - 12 * Math.cos(angle), GROUND, MIDDLE + 0.5 - 12 * Math.sin(angle)));
            player.setKnownMovement(next.subtract(player.position()));
            player.setPos(next);
        });
    }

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

    public static void snowballLuresZombies(GameTestHelper helper) {
        ServerPlayer player = player(helper, 2, MIDDLE);
        player.setShiftKeyDown(true);
        wall(helper, 6, Blocks.STONE);
        ScaryZombie zombie = zombie(helper, 30, 8);
        Vec3 landing = helper.absoluteVec(new Vec3(30.5, GROUND, 20.5));
        helper.runAfterDelay(10, () -> {
            Snowball snowball = new Snowball(helper.getLevel(), player, new ItemStack(Items.SNOWBALL));
            snowball.setPos(landing.add(0, 3, 0));
            helper.getLevel().addFreshEntity(snowball);
        });
        helper.onEachTick(() -> {
            if (zombie.position().closerThan(landing, 2.5)) {
                succeed(helper, player);
            }
        });
    }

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

    public static void woolSilencesStepsAndStopsNoise(GameTestHelper helper) {
        ServerPlayer player = player(helper, 4, MIDDLE);
        wall(helper, 6, Blocks.STONE);
        ScaryZombie zombie = statue(helper, 11, MIDDLE);
        player.setSprinting(true);

        for (Block floor : List.of(Blocks.WOOL.pick(DyeColor.RED), Blocks.CARPET.pick(DyeColor.RED))) {
            helper.getLevel().gameEvent(GameEvent.STEP, player.position(), GameEvent.Context.of(player, floor.defaultBlockState()));
            helper.assertTrue(zombie.getLead() == null, "Heard sprinting on " + floor);
        }
        player.gameEvent(GameEvent.STEP);
        helper.assertTrue(zombie.getLead() != null, "Did not hear sprinting through stone");
        zombie.forgetLead();

        wall(helper, 6, Blocks.WOOL.pick(DyeColor.RED));
        player.gameEvent(GameEvent.STEP);
        helper.assertTrue(zombie.getLead() == null, "Heard sprinting through wool");
        succeed(helper, player);
    }

    public static void rainHidesPlayersInTheOpenButNotUnderARoof(GameTestHelper helper) {
        ServerPlayer player = player(helper, 4, MIDDLE);
        walk(player);
        ScaryZombie zombie = statue(helper, 34, MIDDLE);
        new Looks(helper, zombie, player)
                .check(true, "walking at 30 blocks in dry weather", () -> { })
                .check(false, "walking at 30 blocks in the rain", () -> rain(helper, true))
                .check(true, "walking at 30 blocks under a roof", () -> helper.setBlock(4, GROUND + 4, MIDDLE, Blocks.STONE))
                .succeed();
    }

    public static void configSetsStrengthOfNewZombiesOnly(GameTestHelper helper) {
        ScaryZombie before = statue(helper, 20, MIDDLE);
        TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, helper.getLevel().registryAccess());
        before.saveWithoutId(out);
        CompoundTag saved = out.buildResult();
        ScaryZombie changed;
        ScaryZombie loaded;
        try {
            ScaryZombiesConfig.HEALTH.set(40.0);
            ScaryZombiesConfig.DAMAGE.set(9.0);
            ScaryZombiesConfig.SIGHT_RANGE.set(12.0);
            changed = statue(helper, 24, MIDDLE);
            loaded = ScaryZombiesMod.SCARY_ZOMBIE.get().create(helper.getLevel(), EntitySpawnReason.LOAD);
            loaded.load(TagValueInput.create(ProblemReporter.DISCARDING, helper.getLevel().registryAccess(), saved));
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

    public static void zombieKnockedIntoTheAirStillFollowsItsLead(GameTestHelper helper) {
        ScaryZombie zombie = zombie(helper, 30, MIDDLE);
        zombie.setPos(zombie.position().add(0, 2, 0));
        Vec3 lead = helper.absoluteVec(new Vec3(14.5, GROUND, MIDDLE + 0.5));
        zombie.investigate(lead);
        helper.succeedWhen(() -> helper.assertTrue(zombie.position().closerThan(lead, 2.5), "Zombie did not go to its lead"));
    }

    public static void arrowSlowsAndDrawsTheHordeWithoutRevealingTheShooter(GameTestHelper helper) {
        ServerPlayer player = player(helper, 2, MIDDLE);
        wall(helper, 6, Blocks.STONE);
        ScaryZombie victim = zombie(helper, 30, MIDDLE);
        ScaryZombie friend = zombie(helper, 30, 24);
        // A real arrow, because its impact is a noise of its own that must not replace the clue about the shooter.
        Arrow arrow = new Arrow(helper.getLevel(), player, new ItemStack(Items.ARROW), new ItemStack(Items.BOW));
        arrow.setPos(victim.getEyePosition().add(-2, 0, 0));
        arrow.shoot(1, 0, 0, 1.0F, 0);
        helper.getLevel().addFreshEntity(arrow);
        helper.onEachTick(() -> {
            if (!victim.hasEffect(MobEffects.SLOWNESS)) {
                return;
            }
            for (ScaryZombie zombie : new ScaryZombie[]{victim, friend}) {
                helper.assertTrue(player.position().equals(zombie.getLead()), "Zombie is not looking for the shooter");
                helper.assertTrue(zombie.getTarget() == null, "Zombie knows where the shooter is without seeing them");
            }
            succeed(helper, player);
        });
    }

    public static void fireIsHarmlessButLavaIsNot(GameTestHelper helper) {
        ScaryZombie zombie = statue(helper, 24, MIDDLE);
        var sources = helper.getLevel().damageSources();
        helper.assertTrue(!zombie.hurtServer(helper.getLevel(), sources.onFire(), 4) && !zombie.hurtServer(helper.getLevel(), sources.inFire(), 4), "Fire hurt the zombie");
        helper.assertTrue(zombie.hurtServer(helper.getLevel(), sources.lava(), 4), "Lava did not hurt the zombie");
        helper.succeed();
    }

    public static void zombieFightsBackAgainstOtherMobs(GameTestHelper helper) {
        ScaryZombie zombie = zombie(helper, 24, MIDDLE);
        var golem = helper.spawnWithNoFreeWill(EntityTypes.IRON_GOLEM, new BlockPos(26, GROUND, MIDDLE));
        // Vanilla retaliation ignores a hit on the very first tick of a mob's life.
        helper.runAfterDelay(5, () -> zombie.hurtServer(helper.getLevel(), helper.getLevel().damageSources().mobAttack(golem), 1.0F));
        helper.succeedWhen(() -> helper.assertTrue(zombie.getTarget() == golem, "Zombie did not retaliate"));
    }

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

    public static void naturalSpawnsAreSwappedAndNeverBabies(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var biomes = level.registryAccess().lookupOrThrow(Registries.BIOME);
        for (var key : List.of(Biomes.PLAINS, Biomes.DESERT, Biomes.MUSHROOM_FIELDS)) {
            MobSpawnSettings settings = biomes.getOrThrow(key).value().getAttributes().get(EnvironmentAttributes.NATURAL_MOB_SPAWNS)
                    .applyModifier(EnvironmentAttributes.NATURAL_MOB_SPAWNS.defaultValue());
            var spawns = settings.getMobsToSpawn(MobCategory.MONSTER).unwrap();
            helper.assertTrue(spawns.stream().noneMatch(spawn -> spawn.value().type() == EntityTypes.ZOMBIE), "Vanilla zombies still spawn in " + key);
            int weight = spawns.stream().filter(spawn -> spawn.value().type() == ScaryZombiesMod.SCARY_ZOMBIE.get()).mapToInt(Weighted::weight).sum();
            int expected = key == Biomes.PLAINS ? 90 : key == Biomes.DESERT ? 19 : 0;
            helper.assertTrue(weight == expected, "Weight in " + key + " is " + weight);
        }
        for (int i = 0; i < 200; i++) {
            ScaryZombie zombie = ScaryZombiesMod.SCARY_ZOMBIE.get().create(level, EntitySpawnReason.NATURAL);
            zombie.setPos(helper.absoluteVec(new Vec3(24, GROUND, 16)));
            zombie.finalizeSpawn(level, level.getCurrentDifficultyAt(zombie.blockPosition()), EntitySpawnReason.NATURAL, null);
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
        level.clockManager().setTotalTicks(level.registryAccess().getOrThrow(WorldClocks.OVERWORLD), 6000L);
        return player;
    }

    private static void succeed(GameTestHelper helper, ServerPlayer player) {
        helper.getLevel().getServer().getPlayerList().remove(player);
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

    /** Turns rain on or off for the whole server. Weather is kept in server weather data, which the level copies into its rain level. */
    private static void rain(GameTestHelper helper, boolean raining) {
        ServerLevel level = helper.getLevel();
        WeatherData weather = level.getWeatherData();
        weather.setRaining(raining);
        weather.setRainTime(raining ? 1200 : 0);
        weather.setClearWeatherTime(0);
        level.setRainLevel(raining ? 1.0F : 0.0F);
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
                rain(helper, false);
                helper.getLevel().getServer().getPlayerList().remove(player);
            }).thenSucceed();
        }
    }


    private static void report(String format, double value) {
        LogUtils.getLogger().info("[scaryzombies] " + String.format(format, value));
    }
}
