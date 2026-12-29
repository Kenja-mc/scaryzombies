import json
import math
import os
import re
import shutil
import statistics
import sys
import time

import e2e
from e2e import GAME, GROUND, OUT, PLAYER, ZOMBIE, cmd, held, place, reset

VANILLA = "minecraft:zombie"
FRAMES = GAME / "frames.csv"
ATTACKS = GAME / "attacks.csv"
PLAN = GAME / "dodge.txt"
ROUNDS = 2
WINDUP = 13
SETTINGS = os.environ.get("ATTACKS", "").split() or ["12:0.7:0.6"]
PINGS = [int(ping) for ping in os.environ.get("PINGS", "0,100,200").split(",")]


def crowd(kind, amount, extra="", x=8):
    for i in range(amount):
        e2e.zombie(x + 0.5 + i // 25 * 1.5, z=(i % 25 - 12) * 1.5, tag="p", kind=kind, extra=extra)


def frame_times(seconds):
    start = time.time() * 1000
    time.sleep(seconds)
    end = time.time() * 1000
    time.sleep(0.6)
    times, entities = [], ""
    for line in FRAMES.read_text().splitlines()[:-1]:
        stamp, value = line.split(",", 1)
        if stamp == "entities":
            entities = value
        elif stamp.isdigit() and start <= int(stamp) <= end:
            times.append(int(value) / 1000)
    times.sort()
    slowest = times[-max(1, len(times) // 100):]
    return {"fps": round(1000 * len(times) / sum(times)), "low_1%_fps": round(1000 * len(slowest) / sum(slowest)),
            "worst_ms": round(times[-1], 1), "entities": entities}


def tick_times():
    reply = cmd("tick query")
    average = re.search(r"([\d.]+)\s*ms", reply.split("Average", 1)[1])[1]
    percentiles = dict(re.findall(r"P(\d+): ([\d.]+)ms", reply))
    return {"ms": float(average), **{f"p{k}": float(v) for k, v in percentiles.items()}}


def report(results, name, result):
    results.setdefault(name, []).append(result)
    print(f"{name:32}{result}", flush=True)


def fps(results):
    for _ in range(ROUNDS):
        for amount in (0, 200, 500):
            for kind in (VANILLA, ZOMBIE):
                reset()
                cmd(f"gamemode creative {PLAYER}")
                crowd(kind, amount, extra=",NoAI:1b,Silent:1b")
                time.sleep(3)
                report(results, f"fps {amount} {kind.split(':')[1]}", frame_times(8))
                if amount == 500:
                    e2e.screenshot(f"bench-{kind.split(':')[1]}")


def surround(kind, amount):
    spots = [(x * 1.5, z * 1.5) for x in range(-20, 21) for z in range(-20, 21)]
    spots = sorted((s for s in spots if math.hypot(*s) >= 7), key=lambda s: math.hypot(*s))
    for x, z in spots[:amount]:
        e2e.zombie(x + 0.5, z=z + 0.5, tag="p", kind=kind)


def dodge(legs):
    with held("w", "ctrl"):
        for i in range(legs):
            place(yaw=90 if i % 2 else -90)
            time.sleep(1.5)


def start_hunt(kind, amount):
    reset()
    cmd(f"gamemode spectator {PLAYER}")
    surround(kind, amount)
    time.sleep(8)


def begin_survival():
    cmd(f"gamemode survival {PLAYER}", f"effect give {PLAYER} resistance 120 4 true")


def ticks(results):
    for _ in range(ROUNDS):
        for amount in (150, 300, 600):
            for kind in (VANILLA, ZOMBIE):
                name = kind.split(":")[1]
                start_hunt(kind, amount)
                report(results, f"idle {amount} {name}", tick_times())
                begin_survival()
                dodge(6)
                result = tick_times()
                result["near"] = e2e.count(f"@e[tag=p,x=0,y={GROUND},z=0,distance=..12]")
                report(results, f"hunt {amount} {name}", {**result, **frame_times(1)})


def wait_until_loaded(amount, away):
    corners = " ".join(f"if loaded ~{away + x} ~ ~{away + z}" for x in (-20, 20) for z in (-20, 20))
    for _ in range(180):
        cmd("tag @a remove ready", f"execute as @a[name=!Survivor] at @s {corners} run tag @s add ready")
        if e2e.count("@a[tag=ready]") == amount:
            return
        time.sleep(1)
    raise AssertionError("the land around the bots did not load")


def players(results):
    for amount, away in ((10, 0), (40, 0), (40, 80)):
        for kind in (VANILLA, ZOMBIE):
            reset()
            cmd("weather rain", f"gamemode spectator {PLAYER}", f"bots {amount}")
            wait_until_loaded(amount, away)
            for i in range(25):
                x, z = i % 5 * 3 - 6 + away, i // 5 * 3 - 6 + away
                cmd(f'execute at @a[name=!Survivor] run summon {kind} ~{x} ~ ~{z} {{PersistenceRequired:1b,Tags:["p"]}}')
            zombies = e2e.count("@e[tag=p]")
            time.sleep(10)
            reached = []
            cmd("jfr start")
            for _ in range(10):
                cmd("tag @a remove near", "execute as @a[name=!Survivor] at @s if entity @e[tag=p,distance=..6] run tag @s add near")
                reached.append(e2e.count("@a[tag=near]"))
                time.sleep(1)
            left = e2e.count("@e[tag=p]")
            assert min(zombies, left) > amount * 24, f"zombies are missing: {zombies} arrived and {left} are left of {amount * 25}"
            result = {**tick_times(), "zombies": zombies, "players_with_a_zombie_close": f"{sum(reached) / len(reached):.1f} of {amount}"}
            cmd("jfr stop")
            report(results, f"players {amount} {'idle ' if away else ''}{kind.split(':')[1]}", result)
            cmd("bots 0", "weather clear")


def on_pillar():
    cmd(f"fill 0 {GROUND} 0 0 {GROUND + 5} 0 stone", f"tp {PLAYER} 0.5 {GROUND + 6} 0.5")
    time.sleep(9)


def loud_behind_walls():
    cmd(f"fill -5 {GROUND} -5 5 {GROUND + 5} 5 stone hollow")
    with held("w", "ctrl", "space"):
        for i in range(9):
            place(x=-3.5 if i % 2 else 4.5, yaw=-90 if i % 2 else 90)
            time.sleep(1)


def stress(results):
    for amount in (300, 600):
        for situation in (on_pillar, loud_behind_walls):
            for kind in (VANILLA, ZOMBIE):
                start_hunt(kind, amount)
                begin_survival()
                cmd("jfr start")
                situation()
                result = {**tick_times(), **frame_times(1)}
                cmd("jfr stop")
                report(results, f"stress {situation.__name__} {amount} {kind.split(':')[1]}", result)


def terrain(results):
    cmd("gamerule spawn_mobs false", "time set 6000", "difficulty normal")
    for amount in (150, 300, 600):
        for kind in (VANILLA, ZOMBIE):
            cmd("kill @e[type=!player]", f"gamemode spectator {PLAYER}", f"spreadplayers 0 0 0 5 false {PLAYER}")
            time.sleep(3)
            for i in range(amount):
                cmd(f'summon {kind} 0 150 0 {{PersistenceRequired:1b,Tags:["p"]}}')
            cmd(f"spreadplayers 0 0 1 30 false @e[tag=p]")
            time.sleep(6)
            begin_survival()
            cmd("jfr start")
            with held("w", "ctrl", "space"):
                for i in range(6):
                    cmd(f"spreadplayers 0 0 0 5 false {PLAYER}")
                    time.sleep(1.5)
            result = {**tick_times(), **frame_times(1)}
            cmd("jfr stop")
            report(results, f"terrain {amount} {kind.split(':')[1]}", result)
    e2e.screenshot("bench-terrain")


def attack_log(start):
    rows = [line.split(",") for line in ATTACKS.read_text().splitlines()[start:-1]]
    return [(int(tick), float(gap), int(swing), int(hurt), int(reaction)) for tick, gap, swing, hurt, reaction in rows]


def summarize(rows):
    swings = [i for i, row in enumerate(rows) if row[2] == 0]
    hits = [i for i in range(1, len(rows)) if rows[i][3] > rows[i - 1][3]]
    warnings = [rows[i][2] for i in hits]
    gaps = [rows[max(0, i - max(0, rows[i][2] - WINDUP))][1] for i in hits]
    return {"swings": len(swings), "hits": len(hits), "warning_ticks": statistics.median(warnings) if hits else None,
            "seen_gap": round(statistics.median(gaps), 2) if hits else None, "worst_seen_gap": round(max(gaps), 2) if hits else None}


def vanilla_attacks(results):
    attacks(results, VANILLA)


def attacks(results, kind=ZOMBIE):
    for ping in PINGS:
        e2e.network.ping = ping / 1000
        if ping:
            time.sleep(90)
        for behaviour in ("stand", "back", "side", "walk-away", "sprint-away"):
            rows = []
            for _ in range(4):
                reset()
                cmd("weather rain", f"effect give {PLAYER} resistance 60 4 true")
                PLAN.write_text(f"{behaviour} 5 5 17")
                away = behaviour.endswith("-away")
                place(yaw=90 if away else -90)
                e2e.zombie(4.5 if away else 6.5, kind=kind)
                seen = len(ATTACKS.read_text().splitlines())
                with held(*{"walk-away": ("w",), "sprint-away": ("w", "ctrl")}.get(behaviour, ())):
                    time.sleep(11)
                rows += attack_log(seen)
            report(results, f"attacks {ping}ms {behaviour} {kind.split(':')[1]}", summarize(rows))
        PLAN.write_text("")
    shutil.copy(ATTACKS, OUT)
    e2e.network.ping = 0.0


def configure(setting):
    if setting in ("vanilla", "as-is"):
        return 0
    windup, reach, start = setting.split(":")
    cmd("scaryzombies attack reset", f"scaryzombies attack windupTicks {windup}", f"scaryzombies attack reach {reach}",
        f"scaryzombies attack startRange {start}")
    return int(windup)


def lines_logged():
    return len(ATTACKS.read_text().splitlines())


def outcomes(rows):
    starts = [i for i, row in enumerate(rows) if row[2] == 0]
    for start, end in zip(starts, starts[1:]):
        yield rows[start + 1][4], any(rows[i][3] > rows[i - 1][3] for i in range(start + 1, end))


def reactions(results):
    for ping in PINGS:
        e2e.network.ping = ping / 1000
        if ping:
            time.sleep(90)
        for setting in SETTINGS:
            for behaviour in ("back", "side", "turn"):
                windup = configure(setting)
                PLAN.write_text(f"{behaviour} 1 {windup + 1} {windup + 4}")
                tally = {}
                for _ in range(10):
                    reset()
                    cmd("weather rain", f"effect give {PLAYER} resistance 60 4 true")
                    logged = lines_logged()
                    if behaviour == "turn":
                        place(x=40.5, yaw=90)
                    e2e.zombie(44.5 if behaviour == "turn" else 4.5)
                    time.sleep(12)
                    for reaction, hit in outcomes(attack_log(logged)):
                        hits, swings = tally.get(reaction, (0, 0))
                        tally[reaction] = hits + hit, swings + 1
                PLAN.write_text("")
                report(results, f"reactions {ping}ms {setting} {behaviour}", {k: f"{h}/{n}" for k, (h, n) in sorted(tally.items())})
        PLAN.write_text("")
    e2e.network.ping = 0.0


def fights(results):
    for setting in SETTINGS:
        kind = VANILLA if setting == "vanilla" else ZOMBIE
        windup = configure(setting)
        for behaviour in ("fight-stand", "fight-back"):
            for amount in (1, 3):
                taken, seconds = [], []
                for _ in range(12):
                    reset()
                    cmd("weather rain", f"effect give {PLAYER} resistance 90 4 true", f"item replace entity {PLAYER} weapon.mainhand with iron_sword")
                    PLAN.write_text(f"{behaviour} 6 12 {max(windup, 12) + 4}")
                    for i in range(amount):
                        e2e.zombie(8.5, z=i * 2 + 0.5, tag="p", kind=kind)
                    logged, start = lines_logged(), time.time()
                    while e2e.count("@e[tag=p]") and time.time() - start < 60:
                        time.sleep(0.1)
                    seconds.append(time.time() - start)
                    rows = attack_log(logged)
                    taken.append(sum(rows[i][3] > rows[i - 1][3] for i in range(1, len(rows))))
                    PLAN.write_text("")
                report(results, f"fight {setting} {behaviour} {amount}", {
                    "hits_taken": round(statistics.mean(taken), 2), "spread": round(statistics.stdev(taken), 2),
                    "seconds": round(statistics.mean(seconds), 1), "unfinished": sum(s >= 60 for s in seconds), "all": taken})


def profile(results):
    for kind in (VANILLA, ZOMBIE):
        start_hunt(kind, 300)
        begin_survival()
        cmd("jfr start")
        dodge(12)
        print(f"{kind}: {cmd('jfr stop')}", flush=True)
        time.sleep(3)


def main():
    parts = sys.argv[1:] or ["fps", "ticks"]
    e2e.start_display()
    e2e.prepare_client()
    for jar in (GAME / "mods").glob("bench-tools*"):
        jar.unlink()
    shutil.copy(next(e2e.Path("/bench").glob("*.jar")), GAME / "mods")
    cmd.connect()
    if os.environ.get("ARENA_Y"):
        e2e.build_platform()
    jfr_args = GAME / "jfr.args"
    jfr_args.write_text("-XX:StartFlightRecording=settings=profile,maxsize=200m,dumponexit=true,filename=/out/client.jfr\n")
    e2e.client.jvm_args = f"@{jfr_args}"
    e2e.network.start()
    e2e.client.host = "127.0.0.1"
    e2e.client.start()
    results = {}
    try:
        e2e.client.wait_joined()
        cmd("gamerule max_entity_cramming 0")
        time.sleep(10)
        print(next(line for line in FRAMES.read_text().splitlines() if line.startswith("gpu,")), flush=True)
        for part in parts:
            {"attacks": attacks, "vanilla_attacks": vanilla_attacks, "reactions": reactions, "fights": fights, "fps": fps, "ticks": ticks, "players": players, "profile": profile, "stress": stress, "terrain": terrain}[part](results)
    finally:
        e2e.client.stop()
        (OUT / "bench.json").write_text(json.dumps(results, indent=2))
        e2e.give_results_to_owner()


main()
