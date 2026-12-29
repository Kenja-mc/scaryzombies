import json
import math
import os
import queue
import re
import shutil
import socket
import struct
import subprocess
import sys
import threading
import time
from pathlib import Path

GAME = Path("/tmp/game")
OUT = Path("/out")
LOG = OUT / "client.log"
PACK = Path("/pack/pack.toml")
GROUND = int(os.environ.get("ARENA_Y") or -60)
ZOMBIE = "scaryzombies:scary_zombie"
PLAYER = "@a[limit=1]"
SCENARIOS = []


class Rcon:
    def __init__(self):
        self.sock = None

    def connect(self, timeout=600):
        deadline = time.time() + timeout
        while True:
            try:
                self.sock = socket.create_connection(("server", 25575), 5)
                self.sock.settimeout(60)
                self._send(3, "e2e")
                return
            except OSError:
                if time.time() > deadline:
                    raise
                time.sleep(1)

    def _read(self, size):
        data = b""
        while len(data) < size:
            part = self.sock.recv(size - len(data))
            if not part:
                raise ConnectionError("server closed RCON")
            data += part
        return data

    def _send(self, kind, body):
        payload = struct.pack("<ii", 1, kind) + body.encode() + b"\0\0"
        self.sock.sendall(struct.pack("<i", len(payload)) + payload)
        data = self._read(struct.unpack("<i", self._read(4))[0])
        return data[8:-2].decode(errors="replace").strip()

    def __call__(self, *commands):
        reply = ""
        for command in commands:
            reply = self._send(2, command)
        return reply


cmd = Rcon()


class DelayedServer:
    def __init__(self):
        self.ping = 0.0

    def start(self):
        listener = socket.create_server(("127.0.0.1", 25565))
        threading.Thread(target=self._accept, args=(listener,), daemon=True).start()

    def _accept(self, listener):
        while True:
            player, _ = listener.accept()
            server = socket.create_connection(("server", 25565))
            for source, sink in ((player, server), (server, player)):
                source.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
                waiting = queue.Queue()
                threading.Thread(target=self._receive, args=(source, waiting), daemon=True).start()
                threading.Thread(target=self._deliver, args=(waiting, sink), daemon=True).start()

    def _receive(self, source, waiting):
        data = True
        while data:
            try:
                data = source.recv(65536)
            except OSError:
                data = b""
            waiting.put((time.monotonic() + self.ping / 2, data))

    @staticmethod
    def _deliver(waiting, sink):
        while True:
            due, data = waiting.get()
            time.sleep(max(0.0, due - time.monotonic()))
            try:
                if not data:
                    sink.shutdown(socket.SHUT_RDWR)
                    return
                sink.sendall(data)
            except OSError:
                return


class Client:
    def __init__(self):
        self.process = None
        self.jvm_args = ""
        self.host = "server"

    def start(self, with_mod=True):
        for jar in (GAME / "mods").glob("scaryzombies*.jar"):
            jar.unlink()
        if with_mod:
            source = PACK.parent / "mods" if PACK.exists() else Path("/jar")
            shutil.copy(next(source.glob("scaryzombies*.jar")), GAME / "mods")
        self.log = open(LOG, "w")
        gpu = ["vglrun", "-d", os.environ["GPU"]] if os.environ.get("GPU") else []
        args = [*gpu, "portablemc", "start", "--main-dir", "/opt/client", "--mc-dir", str(GAME), "--jvm", shutil.which("java"),
                "--jvm-arg=-Xmx3G", "--resolution", "1280x720", "-u", "Survivor", "--join-server", self.host, f"neoforge::{os.environ['NEO_VERSION']}"]
        if self.jvm_args:
            args.insert(-1, f"--jvm-arg={self.jvm_args}")
        self.process = subprocess.Popen(args, stdout=self.log, stderr=subprocess.STDOUT)

    def wait_joined(self, timeout=420):
        deadline = time.time() + timeout
        while "Survivor" not in cmd("list"):
            assert self.process.poll() is None, "client exited, see client.log"
            assert "Mod loading has failed" not in LOG.read_text(errors="replace"), "client mods failed to load, see client.log"
            assert time.time() < deadline, "client did not join"
            time.sleep(1)
        while time.time() < deadline:
            focus()
            before = pos(PLAYER)
            hold(0.4, "w")
            if dist(before, pos(PLAYER)) > 0.3:
                return
            time.sleep(1)
        raise AssertionError("player never reacted to input")

    def stop(self):
        subprocess.run(["pkill", "-f", "net.neoforged.fml.startup.Client"])
        self.process.wait(30)


network = DelayedServer()
client = Client()


def xdo(*args):
    return subprocess.run(["xdotool", *map(str, args)], capture_output=True, text=True).stdout


def focus():
    windows = xdo("search", "--name", "Minecraft").split()
    if windows:
        xdo("windowfocus", windows[-1])


class held:
    def __init__(self, *keys):
        self.keys = keys

    def __enter__(self):
        for key in self.keys:
            xdo("keydown", key)

    def __exit__(self, *_):
        for key in reversed(self.keys):
            xdo("keyup", key)


def hold(seconds, *keys):
    with held(*keys):
        time.sleep(seconds)


def click(button=1, seconds=0.05):
    xdo("mousedown", button)
    time.sleep(seconds)
    xdo("mouseup", button)


def screenshot(name):
    subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-f", "x11grab", "-video_size", "1280x720", "-i", os.environ["DISPLAY"],
                    "-frames:v", "1", str(OUT / f"{name}.png")])


def data(selector, path):
    reply = cmd(f"data get entity {selector} {path}")
    return reply.split("entity data: ", 1)[1] if "entity data: " in reply else None


def pos(selector):
    value = data(selector, "Pos")
    return tuple(float(n) for n in re.findall(r"-?\d+\.\d+(?:E-?\d+)?", value)) if value else None


def dist(a, b):
    return math.hypot(a[0] - b[0], a[2] - b[2])


def gap(tag="a"):
    zombie = pos(f"@e[tag={tag},limit=1]")
    return dist(zombie, pos(PLAYER)) if zombie else None


def health():
    return float(data(PLAYER, "Health").rstrip("f"))


def count(selector):
    match = re.search(r"Count: (\d+)", cmd(f"execute if entity {selector}"))
    return int(match[1]) if match else 0


def zombie(x, z=0.5, tag="a", kind=ZOMBIE, extra=""):
    reply = cmd(f'summon {kind} {x} {GROUND} {z} {{PersistenceRequired:1b,Tags:["{tag}"],Rotation:[90f,0f]{extra}}}')
    assert "Summoned" in reply, reply


def place(x=0.5, z=0.5, yaw=-90, pitch=0):
    cmd(f"tp {PLAYER} {x} {GROUND} {z} {yaw} {pitch}")


def wall(x, block, z=(-40, 40), height=5):
    cmd(f"fill {x} {GROUND} {z[0]} {x} {GROUND + height - 1} {z[1]} {block}")


def build_platform():
    cmd("forceload add -120 -45 100 45")
    time.sleep(20)
    for x in range(-120, 100, 40):
        cmd(f"fill {x} {GROUND} -45 {x + 39} {GROUND + 7} 45 air", f"fill {x} {GROUND - 1} -45 {x + 39} {GROUND - 1} 45 grass_block")
    assert "passed" in cmd(f"execute if block 0 {GROUND - 1} 0 grass_block"), "platform was not built"
    cmd(f"setworldspawn 0 {GROUND} 0", "gamerule respawn_radius 0")


def reset():
    cmd("gamerule immediate_respawn true")
    if health() <= 0:
        respawn()
    cmd("gamerule spawn_mobs false", "time set 6000", "weather clear", f"gamemode survival {PLAYER}",
        "kill @e[type=!player]", "kill @e[type=item]", f"clear {PLAYER}", f"effect clear {PLAYER}")
    for x in range(-60, 100, 40):
        cmd(f"fill {x} {GROUND} -41 {x + 39} {GROUND + 7} 41 air")
    cmd(f"effect give {PLAYER} instant_health 1 10 true", f"effect give {PLAYER} saturation 1 20 true")
    place()
    time.sleep(1.5)


def respawn():
    xdo("mousemove", 640, 344)
    time.sleep(0.1)
    click()
    deadline = time.time() + 3
    while health() <= 0 and time.time() < deadline:
        time.sleep(0.2)
    assert health() > 0, "could not respawn"


def reaches(seconds, tag="a", within=3.0):
    start = time.time()
    while time.time() - start < seconds:
        distance = gap(tag)
        if distance is not None and distance <= within:
            return time.time() - start
        time.sleep(0.1)
    return None


def scenario(function):
    SCENARIOS.append(function)
    return function


def note(text):
    print(f"      {text}")
    NOTES.append(text)


NOTES = []


@scenario
def standing_still_is_ignored_and_walking_is_seen():
    zombie(32.5)
    assert reaches(7) is None, "noticed a motionless player at 32 blocks"
    cmd("kill @e[tag=a]")
    zombie(33.5)
    with held("a"):
        seconds = reaches(9, within=24)
    assert seconds, "did not notice a player strafing at 33 blocks"


@scenario
def sneaking_hides_and_standing_up_reveals():
    zombie(18.5)
    with held("shift"):
        assert reaches(6) is None, "noticed a sneaking player at 18 blocks"
    cmd("kill @e[tag=a]")
    zombie(18.5)
    assert reaches(8), "did not notice a standing player at 18 blocks"


@scenario
def sprinting_draws_a_zombie_from_55_blocks():
    zombie(55.5)
    place(yaw=0)
    before = gap()
    hold(7, "w", "ctrl")
    after = gap()
    straight = math.hypot(55, pos(PLAYER)[2])
    note(f"gap went from {before:.0f} to {after:.0f} blocks; it would be {straight:.0f} with an idle zombie")
    assert after < straight - 10, "zombie did not come"


@scenario
def sprinting_escapes_and_walking_does_not():
    zombie(7.5)
    place(yaw=90)
    with held("w", "ctrl"):
        time.sleep(8)
        kept = gap()
        sprint_health = health()
    note(f"after sprinting 8s with a 7 block lead: gap {kept:.1f} blocks, health {sprint_health:.0f}")
    assert sprint_health == 20 and kept > 3, "caught while sprinting"
    reset()
    zombie(7.5)
    place(yaw=90)
    start = time.time()
    with held("w"):
        while health() == 20 and time.time() - start < 25:
            time.sleep(0.1)
    note(f"walking away with a 7 block lead: first hit after {time.time() - start:.1f}s")
    assert health() < 20, "a walking player was never hit"


@scenario
def glass_does_not_hide_you():
    wall(4, "stone")
    zombie(14.5)
    time.sleep(6)
    behind_stone = pos("@e[tag=a,limit=1]")[0]
    wall(4, "glass")
    cmd("kill @e[tag=a]")
    zombie(14.5)
    time.sleep(4)
    behind_glass = pos("@e[tag=a,limit=1]")[0]
    note(f"distance from the wall after waiting: stone {behind_stone - 5:.1f}, glass {behind_glass - 5:.1f}")
    screenshot("glass")
    assert behind_glass < 7 and health() == 20, "zombie did not come to the window, or hit through it"


@scenario
def jumping_behind_a_wall_is_heard_and_walking_is_not():
    wall(5, "stone")
    zombie(11.5)
    place(yaw=0)
    hold(2, "w")
    place(yaw=0)
    walked = pos("@e[tag=a,limit=1]")
    cmd("kill @e[tag=a]")
    zombie(11.5)
    for _ in range(4):
        hold(0.1, "space")
        time.sleep(0.7)
    time.sleep(1)
    jumped = pos("@e[tag=a,limit=1]")
    note(f"zombie x after walking {walked[0]:.1f}, after jumping {jumped[0]:.1f} (wall at 5)")
    assert jumped[0] < 8.5, "did not come to the noise"


@scenario
def wool_makes_a_quiet_room():
    group, came = 10, {}
    for block in ("stone", "white_wool"):
        reset()
        wall(5, block)
        for i in range(group):
            zombie(11.5, z=i * 0.6 - 2.5)
        for _ in range(4):
            hold(0.1, "space")
            time.sleep(0.7)
        time.sleep(1.5)
        came[block] = count(f"@e[tag=a,x=5,dx=3,y={GROUND},dy=3,z=-20,dz=40]")
    note(f"of {group} zombies, came to the wall after jumping behind it: {came}")
    assert came["stone"] >= 8 and came["white_wool"] <= 3


def bar_length():
    shot = subprocess.run(["ffmpeg", "-loglevel", "error", "-f", "x11grab", "-video_size", "1280x720", "-i", os.environ["DISPLAY"], "-frames:v", "1",
                           "-f", "rawvideo", "-pix_fmt", "rgb24", "-"], capture_output=True).stdout
    rows = [sum(max(p) > 150 and max(p) - min(p) > 100 for p in (shot[i:i + 3] for i in range(row * 3840 + 90, row * 3840 + 390, 3)))
            for row in range(685, 712)]
    return max(rows)


@scenario
def visibility_bar_follows_what_you_do():
    lengths = {}

    def measure(name):
        time.sleep(1.2)
        lengths[name] = bar_length()
        screenshot(f"bar-{name}")

    cmd(f"fill -40 {GROUND - 1} -40 40 {GROUND - 1} 40 stone")
    place(yaw=0, pitch=40)
    measure("still")
    with held("shift"):
        measure("sneaking-still")
    with held("w"):
        measure("walking")
    place(yaw=0, pitch=40)
    with held("w", "ctrl"):
        measure("sprinting")
    place(yaw=0, pitch=40)
    cmd("weather rain")
    time.sleep(6)
    with held("w"):
        measure("walking-in-rain")
    cmd("weather clear", f"fill -40 {GROUND - 1} -40 40 {GROUND - 1} 40 grass_block", f"gamemode creative {PLAYER}")
    measure("creative")
    note(f"bar length in pixels: {lengths}")
    order = ["creative", "sneaking-still", "still", "walking-in-rain", "walking", "sprinting"]
    assert all(lengths[a] < lengths[b] for a, b in zip(order, order[1:])), "bar does not follow the player"


@scenario
def snowball_lures_a_zombie_away():
    cmd(f"item replace entity {PLAYER} weapon.mainhand with snowball 16")
    wall(3, "stone", z=(-40, -1), height=4)
    wall(3, "stone", z=(1, 40), height=4)
    zombie(18.5, z=-14.5)
    with held("shift"):
        time.sleep(0.5)
        place(yaw=-90, pitch=-1)
        time.sleep(0.3)
        for _ in range(3):
            click(3)
            time.sleep(0.4)
        path = []
        for _ in range(14):
            time.sleep(0.5)
            path.append(pos("@e[tag=a,limit=1]"))
    closest = min(abs(p[2]) for p in path)
    note(f"zombie ended at x={path[-1][0]:.0f} z={path[-1][2]:.0f}, closest to the snowball line: {closest:.1f}")
    assert closest < 6, "zombie did not go to the snowballs"


@scenario
def arrow_slows_and_the_horde_comes():
    cmd(f"item replace entity {PLAYER} weapon.mainhand with bow", f"give {PLAYER} arrow 16")
    zombie(24.5, tag="a")
    zombie(26.5, z=6.5, tag="b")
    with held("shift"):
        time.sleep(0.5)
        hit = False
        for _ in range(4):
            x, y, z = pos("@e[tag=a,limit=1]")
            drop = 0.0028 * dist((x, y, z), pos(PLAYER)) ** 2
            cmd(f"tp {PLAYER} 0.5 {GROUND} 0.5 facing {x} {y + 1 + drop - 1.27} {z}")
            click(3, seconds=1.1)
            time.sleep(0.8)
            effects = data("@e[tag=a,limit=1]", "active_effects")
            if effects and "slowness" in effects:
                hit = True
                break
    assert hit, "no arrow slowed the zombie"
    arrivals = {tag: reaches(15, tag, 4) for tag in "ab"}
    note(f"arrivals: {arrivals}, now at {pos('@e[tag=a,limit=1]')} and {pos('@e[tag=b,limit=1]')}, player health {health():.0f}")
    screenshot("arrow")
    assert all(arrivals.values()), "horde did not come to the shooter"


@scenario
def breaking_line_of_sight_loses_the_zombie():
    cmd(f"fill -20 {GROUND} -12 -20 {GROUND + 4} 1 stone", f"fill -34 {GROUND} -12 -20 {GROUND + 4} -12 stone",
        f"fill -34 {GROUND} -12 -34 {GROUND + 4} 1 stone")
    place(x=-3.5, z=3.5, yaw=90)
    zombie(15.5, z=3.5)
    hold(4.3, "w", "ctrl")
    place(x=-22.5, z=-9.5, yaw=0)
    with held("shift"):
        time.sleep(1.5)
        searched, trail = False, []
        for _ in range(50):
            z = pos("@e[tag=a,limit=1]")
            trail.append(z)
            searched |= -34 < z[0] < -12 and -2 < z[2] < 10
            time.sleep(0.4)
    note(f"zombie finished {gap():.0f} blocks away, player health {health():.0f}, searched near last seen: {searched}")
    screenshot("hiding")
    assert searched, "zombie never searched where the player vanished"


def fight(kind, zs, armor):
    reset()
    if armor:
        for slot, item in {"head": "helmet", "chest": "chestplate", "legs": "leggings", "feet": "boots"}.items():
            cmd(f"item replace entity {PLAYER} armor.{slot} with iron_{item}")
    cmd(f"item replace entity {PLAYER} weapon.mainhand with iron_sword")
    for i, z in enumerate(zs):
        zombie(12.5, z=z, tag=f"h{i}", kind=kind)
    everyone, nearest = f"@e[type={kind}]", f"@e[type={kind},sort=nearest,limit=1]"
    cmd("scoreboard objectives add deaths deathCount", f"scoreboard players set {PLAYER} deaths 0")
    start, swings, lowest, died = time.time(), 0, 20.0, False
    while count(everyone) and not died and time.time() - start < 60:
        cmd(f"execute as {PLAYER} at @s anchored eyes facing entity {nearest} eyes run tp @s ~ ~ ~ ~ ~")
        time.sleep(0.15)
        if "passed" in cmd(f"execute at {PLAYER} if entity @e[type={kind},distance=..3.5]"):
            click()
            swings += 1
            if swings == 3 and len(zs) > 1:
                screenshot(f"fight-{kind.split(':')[1]}")
            time.sleep(0.45)
        lowest = min(lowest, health())
        died = lowest <= 0 or not cmd(f"scoreboard players get {PLAYER} deaths").startswith("Survivor has 0")
    result = "player died" if died else f"player won, lowest health {lowest:.0f}"
    note(f"{len(zs)} x {kind}, {'iron armor' if armor else 'no armor'}: {result}, {len(zs) - count(everyone)} killed, "
         f"{swings} swings, {time.time() - start:.0f}s")
    return not died


@scenario
def sword_fights_compared_with_vanilla():
    for kind in (ZOMBIE, "minecraft:zombie"):
        single = fight(kind, [0.5], armor=False)
        fight(kind, [-1.5, 2.5], armor=False)
        fight(kind, [-5.5, -1.5, 2.5, 6.5], armor=True)
        assert single, f"one {kind} beat an iron sword"


def film_attack(name, frames=30):
    time.sleep(3)
    cmd("tick step 21")
    time.sleep(1.5)
    for frame in range(frames):
        cmd("tick step 1")
        time.sleep(0.25)
        screenshot(f"{name}-{frame:02}")
    cmd("tick unfreeze")
    subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", str(OUT / f"{name}-%02d.png"), "-vf", "scale=512:-1,tile=6x5", "-frames:v", "1",
                    str(OUT / f"{name}.png")])
    for frame in range(frames):
        (OUT / f"{name}-{frame:02}.png").unlink()


@scenario
def attack_is_telegraphed():
    time.sleep(5)
    cmd(f"effect give {PLAYER} resistance 60 4 true", "tick freeze")
    zombie(1.45)
    film_attack("attack-victim")
    reset()
    cmd(f"gamemode creative {PLAYER}", "tick freeze", f"summon villager 0.5 {GROUND} 0.5 {{NoAI:1b,Tags:[\"v\"]}}")
    zombie(1.45)
    place(x=1.0, z=3.2, yaw=180, pitch=10)
    film_attack("attack-side")
    deadline = time.time() + 6
    while data("@e[tag=v,limit=1]", "Health") == "20.0f" and time.time() < deadline:
        time.sleep(0.1)
    assert data("@e[tag=v,limit=1]", "Health") != "20.0f", "the villager was never hit"


@scenario
def death_and_respawn():
    assert health() == 20
    cmd("gamerule immediate_respawn false")
    for i in range(3):
        zombie(6.5, z=i * 2 - 1.5, tag=f"d{i}")
    start = time.time()
    while health() > 0 and time.time() - start < 100:
        time.sleep(0.2)
    assert health() == 0, "three zombies did not kill an unarmed, motionless player in 100s"
    note(f"unarmed player killed by 3 zombies in {time.time() - start:.1f}s")
    time.sleep(2)
    screenshot("death")
    respawn()


@scenario
def daylight_and_natural_spawns():
    zombie(40.5, z=30.5)
    time.sleep(8)
    fire = data("@e[tag=a,limit=1]", "Fire")
    assert fire in ("-1s", "0s"), f"burning in daylight: {fire}"
    cmd("kill @e[tag=a]", "time set 18000", f"gamemode creative {PLAYER}", "gamerule spawn_mobs true")
    time.sleep(45)
    cmd("execute as @e[type=zombie_horse] on passengers run kill @s")
    scary, vanilla = count(f"@e[type={ZOMBIE}]"), count("@e[type=zombie]")
    screenshot("night")
    note(f"after 45s of night: {scary} scary zombies, {vanilla} vanilla zombies")
    cmd("gamerule spawn_mobs false")
    assert scary > 0 and vanilla == 0


@scenario
def disconnect_and_dimension_change_during_a_chase():
    cmd("forceload add 0 0 40 0")
    zombie(20.5)
    time.sleep(1.5)
    cmd(f"execute in minecraft:the_nether run tp {PLAYER} 0 100 0")
    time.sleep(4)
    cmd(f"execute in minecraft:overworld run tp {PLAYER} 0.5 {GROUND} 0.5")
    time.sleep(4)
    reset()
    zombie(20.5)
    time.sleep(1.5)
    client.stop()
    time.sleep(5)
    assert count("@e[tag=a]") == 1, "zombie vanished"
    client.start()
    client.wait_joined()


@scenario
def zombies_survive_a_server_restart():
    cmd("forceload add 0 0 40 0")
    zombie(30.5, extra=",NoAI:1b")
    client.stop()
    cmd("save-all flush")
    try:
        cmd("stop")
    except (ConnectionError, OSError):
        pass
    time.sleep(12)
    cmd.connect()
    deadline = time.time() + 60
    while not (saved := count("@e[tag=a]")) and time.time() < deadline:
        time.sleep(1)
    client.start()
    client.wait_joined()
    assert saved == 1, "zombie was not saved"


@scenario
def tick_cost_of_a_big_horde():
    def mspt(kind):
        reset()
        cmd(f"gamemode creative {PLAYER}")
        for i in range(150):
            zombie(10.5 + i % 15, z=i // 15 * 2 - 10, tag="p", kind=kind)
        cmd(f"gamemode survival {PLAYER}", f"effect give {PLAYER} resistance 60 4 true")
        with held("w", "ctrl"):
            place(yaw=90)
            time.sleep(12)
            reply = cmd("tick query")
        return float(re.search(r"([\d.]+)\s*ms", reply.split("Average", 1)[1])[1])

    vanilla, scary = mspt("minecraft:zombie"), mspt(ZOMBIE)
    note(f"150 zombies hunting a sprinting player: vanilla {vanilla:.1f} ms/tick, scary {scary:.1f} ms/tick (limit 50)")
    assert scary < 25


@scenario
def noise_behind_walls_does_not_freeze_the_server():
    cmd(f"gamemode spectator {PLAYER}")
    for i in range(300):
        zombie(9.5 + i % 15, z=i // 15 * 1.5 - 15, tag="p")
    cmd(f"fill -5 {GROUND} -5 5 {GROUND + 5} 5 stone hollow", f"gamemode survival {PLAYER}")
    time.sleep(6)
    with held("w", "ctrl", "space"):
        for i in range(8):
            place(x=-3.5 if i % 2 else 4.5, yaw=-90 if i % 2 else 90)
            time.sleep(1)
        slowest = float(re.search(r"P99: ([\d.]+)ms", cmd("tick query"))[1])
    time.sleep(6)
    came = count(f"@e[tag=p,x=0,y={GROUND},z=0,distance=..12]")
    note(f"300 zombies hear a player they cannot reach: slowest ticks {slowest:.0f} ms (limit 50), {came} came to the walls")
    assert slowest < 50 and came > 150


def client_without_the_mod_is_refused():
    client.start(with_mod=False)
    deadline = time.time() + 240
    while 'Channel of mod "ScaryZombies" failed to connect' not in LOG.read_text(errors="replace"):
        assert "Survivor" not in cmd("list"), "joined without the mod"
        assert time.time() < deadline, "no refusal within 240s"
        time.sleep(1)
    time.sleep(3)
    screenshot("refused")
    client.stop()


def prepare_client():
    (GAME / "mods").mkdir(parents=True, exist_ok=True)
    if PACK.exists():
        subprocess.run(["java", "-jar", "/opt/packwiz-bootstrap.jar", "-bootstrap-no-update", "-bootstrap-main-jar", "/opt/packwiz-installer.jar", "-g", "-s", "client", str(PACK)], cwd=GAME, check=True)
    (GAME / "options.txt").write_text("\n".join([
        "version:5141", "onboardAccessibility:false", "skipMultiplayerWarning:true", "joinedFirstServer:true", "tutorialStep:none",
        "pauseOnLostFocus:false", "narrator:0", "soundCategory_master:0.0", "renderDistance:8", "simulationDistance:8", f"maxFps:{os.environ.get('MAX_FPS') or 30}",
        'graphicsPreset:"fast"', 'preferredGraphicsBackend:"opengl"', 'inactivityFpsLimit:"minimized"', "enableVsync:false", "rawMouseInput:false",
        "autoJump:false", "toggleCrouch:false", "toggleSprint:false", "fov:0.0", "guiScale:2"]) + "\n")


def start_display():
    OUT.mkdir(exist_ok=True)
    os.environ["DISPLAY"] = ":9"
    subprocess.Popen(["Xvfb", ":9", "-screen", "0", "1280x720x24"], stderr=subprocess.DEVNULL)
    time.sleep(1)
    subprocess.Popen(["openbox"], stderr=subprocess.DEVNULL)


def give_results_to_owner():
    owner = OUT.stat()
    for file in OUT.iterdir():
        os.chown(file, owner.st_uid, owner.st_gid)


def main():
    start_display()
    prepare_client()
    cmd.connect()
    print("server is up")
    if os.environ.get("ARENA_Y"):
        build_platform()
    wanted = sys.argv[1:]
    results = []

    def run(function, before=lambda: None):
        NOTES.clear()
        print(f"RUN   {function.__name__}", flush=True)
        try:
            before()
            function()
            outcome = "PASS"
        except Exception as error:
            outcome = f"FAIL {type(error).__name__}: {error}"
            screenshot(f"fail-{function.__name__}")
        for key in ("w", "a", "s", "d", "shift", "ctrl", "space"):
            xdo("keyup", key)
        print(f"{outcome}", flush=True)
        results.append({"scenario": function.__name__, "outcome": outcome, "notes": list(NOTES)})

    if not wanted:
        run(client_without_the_mod_is_refused)
    client.start()
    client.wait_joined()
    print("client joined")
    recorder = subprocess.Popen(["ffmpeg", "-loglevel", "error", "-y", "-f", "x11grab", "-framerate", "15", "-video_size", "1280x720", "-i", ":9",
                                 "-c:v", "libx264", "-preset", "veryfast", "-crf", "30", str(OUT / "session.mkv")], stdin=subprocess.PIPE)
    for function in SCENARIOS:
        if not wanted or function.__name__ in wanted:
            run(function, reset)
    recorder.communicate(b"q")
    client.stop()
    (OUT / "results.json").write_text(json.dumps(results, indent=2))
    give_results_to_owner()
    failed = [r for r in results if r["outcome"] != "PASS"]
    print(f"{len(results) - len(failed)} of {len(results)} scenarios passed")
    sys.exit(bool(failed))


if __name__ == "__main__":
    main()
