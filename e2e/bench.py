"""Measures frame times and server tick times with vanilla and scary zombies side by side.

Usage: bench.py [fps] [ticks] [profile] [stress] [terrain]    Runs fps and ticks by default. Results go to /out/bench.json.
The last three also leave Java Flight Recorder files in /srv/mc/debug on the server.
"""
import json
import math
import os
import re
import shutil
import sys
import time

import e2e
from e2e import GAME, GROUND, OUT, PLAYER, ZOMBIE, cmd, held, place, reset

VANILLA = "minecraft:zombie"
FRAMES = GAME / "frames.csv"
ROUNDS = 2


def crowd(kind, amount, extra="", x=8):
    """Rows of 25 zombies in front of the player."""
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
    """Standing crowds, so both kinds put the same picture on the screen."""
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
    """Zombies on all sides, 7 to about 25 blocks away, so that both kinds notice the player."""
    spots = [(x * 1.5, z * 1.5) for x in range(-20, 21) for z in range(-20, 21)]
    spots = sorted((s for s in spots if math.hypot(*s) >= 7), key=lambda s: math.hypot(*s))
    for x, z in spots[:amount]:
        e2e.zombie(x + 0.5, z=z + 0.5, tag="p", kind=kind)


def dodge(legs):
    """Sprints back and forth through the middle of the crowd."""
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
    """The same crowds without a player to hunt, and then hunting one."""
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


def on_pillar():
    """In plain sight, but out of reach, so that every path fails."""
    cmd(f"fill 0 {GROUND} 0 0 {GROUND + 5} 0 stone", f"tp {PLAYER} 0.5 {GROUND + 6} 0.5")
    time.sleep(9)


def loud_behind_walls():
    """Never seen, but heard all the time."""
    cmd(f"fill -5 {GROUND} -5 5 {GROUND + 5} 5 stone hollow")
    with held("w", "ctrl", "space"):
        for i in range(9):
            place(x=-3.5 if i % 2 else 4.5, yaw=-90 if i % 2 else 90)
            time.sleep(1)


def stress(results):
    """Situations that make mobs plan paths over and over."""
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
    """Crowds on generated land. Needs LEVEL_TYPE=minecraft:normal and no ARENA_Y."""
    cmd("gamerule doMobSpawning false", "time set 6000", "difficulty normal")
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


def profile(results):
    """Records where the server spends its time. Kept apart, because recording costs time itself."""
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
    for jar in (GAME / "mods").glob("frame-recorder*"):
        jar.unlink()
    shutil.copy(next(e2e.Path("/bench").glob("*.jar")), GAME / "mods")
    cmd.connect()
    if os.environ.get("ARENA_Y"):
        e2e.build_platform()
    e2e.client.jvm_args = "-XX:StartFlightRecording=settings=profile,maxsize=200m,dumponexit=true,filename=/out/client.jfr"
    e2e.client.start()
    results = {}
    try:
        e2e.client.wait_joined()
        cmd("gamerule maxEntityCramming 0")
        time.sleep(10)
        print(next(line for line in FRAMES.read_text().splitlines() if line.startswith("gpu,")), flush=True)
        for part in parts:
            {"fps": fps, "ticks": ticks, "profile": profile, "stress": stress, "terrain": terrain}[part](results)
    finally:
        e2e.client.stop()
        (OUT / "bench.json").write_text(json.dumps(results, indent=2))
        e2e.give_results_to_owner()


main()
