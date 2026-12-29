# ScaryZombies

Fast zombies that hunt by sight, sound and smell, and roam in hordes. Inspired by Shotbow's MineZ, and made for the
[Shattered Stars](https://github.com/Kenja-mc/shattered_stars) modpack.

Runs on NeoForge for Minecraft 26.4.1. It must be installed on both the server and the client.
Made for multiplayer: the server decides everything, and in our benchmark 1000 zombies hunting 40 players cost about as much as vanilla zombies.

## What the zombies do

- **See:** sprinting makes you visible from much farther away. Sneaking, crawling, standing still, night, rain and a worn zombie head hide you. Glass does not, and at night neither does standing in torchlight.
- **Hear:** sprinting, jumping, fighting, digging, doors, snowballs and explosions draw them in. Walking and sneaking are silent. Wool stops noise, and so do wool and carpet under your feet, like with a warden.
- **Smell:** very close zombies find you through walls.
- **Search:** if you break line of sight, they run to where they last saw you, search the area, then give up.
- **Call:** a zombie that spots you alerts the ones around it.
- **Hit:** they raise their arms for a good half second, then slam them down. The hit only lands if you are still within reach of the arms, so stepping back, sideways or behind a door saves you. Walking on as if nothing happened does not.
- **Switch:** a zombie turns to another player who is much closer.
- **Roam:** idle zombies gather and wander as a group.
- **Chase:** they are slightly slower than a sprinting player, and they swim.
- **Arrows** slow them for 3 seconds, but the horde comes to where you shot from.

Hits are fair with a bad connection too: the server waits for your ping and judges you by what you saw on your own screen.

The bar with the eye in the bottom left corner shows how visible you are. A full bar is a sprint in daylight.

They ignore fire and sunlight, but not lava. They replace vanilla zombies in natural spawns. Spawners, structures and zombie horsemen are unchanged.

## Settings

| To change | Edit |
|---|---|
| Health, damage, attack windup and reach, sight, smell, memory, horde and speed | `config/scaryzombies-local.toml`, or Mods > ScaryZombies > Config in game |
| Hide the visibility bar | `config/scaryzombies-client.toml`, or the same screen in game |
| How far each noise carries | Data map [`scaryzombies:loudness`](src/main/resources/data/scaryzombies/data_maps/game_event/loudness.json), from a datapack |
| Natural spawns | Biome modifier [`scaryzombies:replace_zombies`](src/main/resources/data/scaryzombies/neoforge/biome_modifier/replace_zombies.json). Override it with `{"type": "neoforge:none"}` to keep vanilla zombies |

### Tuning attacks during a playtest

Operators can change attacks on a running server. A change applies to every zombie from its next attack, and it is saved to the config file.

| Command | Effect |
|---|---|
| `/scaryzombies attack` | Show the current values |
| `/scaryzombies attack windupTicks <ticks>` | How long they raise their arms before the hit |
| `/scaryzombies attack reach <blocks>` | How far the hit reaches |
| `/scaryzombies attack startRange <blocks>` | How close they come before they start. Closer means you must step farther to dodge |
| `/scaryzombies attack maxLagTicks <ticks>` | The most ping they make up for |
| `/scaryzombies attack reset` | Back to the defaults |

The defaults come from the `reactions` and `fights` benchmarks. A player who starts to step away within about 430 ms dodges most hits, with 0 to 200 ms ping.
Bots cannot tell if that is fun, so try these against each other, without telling players which one is on:

| Variant | Commands after a `reset` | Compared to the default |
|---|---|---|
| A | none | Most players can dodge |
| B | `windupTicks 10` | Only quick players dodge |
| C | `windupTicks 14` | More time, less danger |

Ask after each: did you see the hit coming, did any hit feel unfair, and were you scared?

## Development

Needs Java 25.

```bash
./gradlew build               # jar in build/libs
./gradlew runGameTestServer   # in-game AI tests
./gradlew runClient
```

Do not commit AI-generated code comments. CI rejects every code comment, because it cannot tell who wrote one.

### End-to-end tests

`e2e/` plays the released jar in two containers: a dedicated server, and a real client driven by key and mouse input.
Results, screenshots and a recording land in `e2e/out`. The first run downloads Minecraft.

```bash
./gradlew clean build && cd e2e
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

`e2e/bench.py` compares vanilla and scary zombies. Results go to `e2e/out/bench.json`. Name the parts to run, or get the first two:

| Part | Measures |
|---|---|
| `attacks` | Warning before a hit, and the gap you see when it lands, for a player who stands, dodges or runs. `PINGS=0,100,200` sets the simulated pings |
| `vanilla_attacks` | The same with vanilla zombies |
| `reactions` | Hits for every reaction time, as `ticks: hits/swings`, for a player who steps back, steps aside, or turns while walking away |
| `fights` | Hits taken and time to win with an iron sword, against 1 and 3 zombies |
| `fps` | Frame times with standing crowds |
| `ticks` | Tick times with idle and hunting crowds |
| `players` | Tick times of a busy server with up to 40 simulated players |
| `stress` | Crowds that cannot reach the player they see or hear |
| `terrain` | Crowds on generated land. Needs `LEVEL_TYPE=minecraft:normal` and no `ARENA_Y` |
| `profile` | Nothing by itself. Records where the server spends its time |

`ATTACKS="12:0.7:0.6 10:0.7:0.6"` sets the windup, reach and start range that `reactions` and `fights` try. `vanilla` is also possible for `fights`.

`players`, `stress`, `terrain` and `profile` leave Java Flight Recorder files in `/srv/mc/debug` in the server container.

```bash
./gradlew clean build benchJar && cd e2e
BENCH=1 GPU=egl0 MAX_FPS=260 docker compose run --build --rm client python3 -u /e2e/bench.py fps ticks players stress
docker compose down -v
```

