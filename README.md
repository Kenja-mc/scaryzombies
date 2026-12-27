# ScaryZombies

Fast zombies that hunt by sight, sound and smell, and roam in hordes. Inspired by Shotbow's MineZ, and made for the
[Shattered Stars](https://github.com/Kenja-mc/shattered_stars) modpack.

Runs on NeoForge for Minecraft 1.21.1. It must be installed on both the server and the client.
Made for multiplayer: the server decides everything, and in our benchmark 1000 zombies hunting 40 players cost about as much as vanilla zombies.

## What the zombies do

- **See:** sprinting makes you visible from much farther away. Sneaking, crawling, standing still, night, rain and a worn zombie head hide you. Glass does not.
- **Hear:** sprinting, jumping, fighting, digging, doors, snowballs and explosions draw them in. Walking and sneaking are silent. Wool stops noise, and so do wool and carpet under your feet, like with a warden.
- **Smell:** very close zombies find you through walls.
- **Search:** if you break line of sight, they run to where they last saw you, search the area, then give up.
- **Call:** a zombie that spots you alerts the ones around it.
- **Roam:** idle zombies gather and wander as a group.
- **Chase:** they are slightly slower than a sprinting player, and they swim.
- **Arrows** slow them for 3 seconds, but the horde comes to where you shot from.

The bar with the eye in the bottom left corner shows how visible you are. A full bar is a sprint in daylight.

They ignore fire and sunlight, but not lava. They replace vanilla zombies in natural spawns. Spawners and structures are unchanged.

## Settings

| To change | Edit |
|---|---|
| Health, damage, sight, smell, memory, horde and speed | `config/scaryzombies-common.toml`, or Mods > ScaryZombies > Config in game |
| Hide the visibility bar | `config/scaryzombies-client.toml`, or the same screen in game |
| How far each noise carries | Data map [`scaryzombies:loudness`](src/main/resources/data/scaryzombies/data_maps/game_event/loudness.json), from a datapack |
| Natural spawns | Biome modifier [`scaryzombies:replace_zombies`](src/main/resources/data/scaryzombies/neoforge/biome_modifier/replace_zombies.json). Override it with `{"type": "neoforge:none"}` to keep vanilla zombies |

## Development

Needs Java 21.

```bash
./gradlew build               # jar in build/libs
./gradlew runGameTestServer   # in-game AI tests
./gradlew runClient
```

### End-to-end tests

`e2e/` plays the released jar in two containers: a dedicated server, and a real client driven by key and mouse input.
Results, screenshots and a recording land in `e2e/out`. The first run downloads Minecraft.

```bash
./gradlew build && cd e2e
docker compose run --build --rm client                                            # every scenario
docker compose run --rm client python3 -u /e2e/e2e.py glass_does_not_hide_you     # one scenario
docker compose down -v                                                            # do this after every new build
```

Nothing opens on your screen, and `compose.yaml` caps memory and CPU. Set these variables to change a run:

| Variable | Meaning |
|---|---|
| `PACK` | Path to a packwiz pack. Server and client are then installed from it, and it must include ScaryZombies |
| `NEO_VERSION` | NeoForge version, if the pack needs a newer one |
| `ARENA_Y` | Height for a test platform, such as `200`. Needed when the world is not flat |
| `GPU` | Render on a real GPU: `egl0`, `egl1` and so on. Without it, the CPU renders |

### Benchmarks

`e2e/bench.py` compares vanilla and scary zombies: frame times, tick times, and situations that are hard on pathfinding.
Its docstring lists the parts.

```bash
./gradlew build benchJar && cd e2e
BENCH=1 GPU=egl0 MAX_FPS=260 docker compose run --build --rm client python3 -u /e2e/bench.py fps ticks players stress
docker compose down -v
```

### Porting to 26.1.2

A trial compile against NeoForge 26.1.2.130 showed what has to change:

- **Package and class renames:** `ResourceLocation`, `Zombie`, `AbstractVillager`, `AbstractArrow`, `MobSpawnType`, `MOVEMENT_SLOWDOWN`.
- **`entity/ai`:** only `Level.isNight()`.
- **`ScaryZombie`:** the `hurt`, `isInvulnerableTo`, `handleAttributes`, `supportsBreakDoorGoal` and `getSkull` overrides.
- **`ScaryZombiesMod`:** entity type and spawn egg registration.
- **`ReplaceSpawnsBiomeModifier`:** the spawner list type.
- **`ScaryZombieRenderer`:** render states.
- **Game tests:** registration. The annotations are gone since 1.21.5.
