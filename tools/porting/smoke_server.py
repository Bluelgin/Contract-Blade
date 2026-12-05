#!/usr/bin/env python3
"""Opt-in native server smoke. Never operates on or copies a player world."""
import os
import queue
import signal
import secrets
import socket
import struct
import subprocess
import sys
import threading
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
CRASH = os.environ.get("CONTRACT_PORT_ESCROW_CRASH") == "1"
SHRINE = CRASH or os.environ.get("CONTRACT_PORT_SLASHBLADE") == "1"
WORLD = ROOT / "run" / ("native-shrine-ci-server" if SHRINE else "native-gameplay-ci-server")

def configure_world(world):
    global RCON_PORT, RCON_PASSWORD
    world.mkdir(parents=True, exist_ok=True)
    # Keep RCON on the local disposable CI server; never expose or log credentials.
    with socket.socket() as reserved:
        reserved.bind(("127.0.0.1", 0))
        RCON_PORT = reserved.getsockname()[1]
    RCON_PASSWORD = secrets.token_hex(24)
    (world / "eula.txt").write_text("eula=true\n", encoding="utf-8")
    (world / "server.properties").write_text(
        "online-mode=false\n"
        "server-ip=127.0.0.1\n"
        "level-type=minecraft:flat\n"
        "generate-structures=false\n"
        'generator-settings={"layers":[{"block":"minecraft:bedrock","height":1},{"block":"minecraft:dirt","height":2},{"block":"minecraft:grass_block","height":1}],"biome":"minecraft:plains"}\n'
        "view-distance=2\n"
        "simulation-distance=2\n"
        "enable-rcon=true\n"
        f"rcon.port={RCON_PORT}\n"
        f"rcon.password={RCON_PASSWORD}\n"
        "broadcast-rcon-to-ops=false\n"
        "level-name=contract-port-smoke-world\n"
        "motd=Contract Blade port test - disposable world\n"
        "enable-command-block=false\n"
        "max-players=1\n", encoding="utf-8")

def recv_exact(sock, size):
    data = bytearray()
    while len(data) < size:
        part = sock.recv(size - len(data))
        if not part:
            raise OSError("RCON connection closed")
        data.extend(part)
    return bytes(data)

def send_packet(sock, request_id, kind, value):
    data = struct.pack("<ii", request_id, kind) + value.encode("utf-8") + b"\x00\x00"
    sock.sendall(struct.pack("<i", len(data)) + data)

def read_packet(sock):
    size = struct.unpack("<i", recv_exact(sock, 4))[0]
    if not 10 <= size <= 65536:
        raise OSError("Invalid RCON packet size")
    data = recv_exact(sock, size)
    request_id, kind = struct.unpack("<ii", data[:8])
    return request_id, kind

def rcon_command(command):
    deadline = time.monotonic() + 15
    while True:
        try:
            connection = socket.create_connection(("127.0.0.1", RCON_PORT), timeout=2)
            break
        except OSError:
            if time.monotonic() >= deadline:
                raise
            time.sleep(0.25)
    with connection as sock:
        sock.settimeout(110)
        send_packet(sock, 1, 3, RCON_PASSWORD)
        request_id, kind = read_packet(sock)
        if request_id != 1 or kind != 2:
            raise OSError("RCON authentication rejected")
        send_packet(sock, 2, 2, command)
        request_id, kind = read_packet(sock)
        if request_id != 2 or kind != 0:
            raise OSError("RCON command acknowledgement missing")

def boot_and_verify(command, markers, *, crash_stage=None):
    output = queue.Queue()
    print(f"Launching isolated NeoForge + TLM: {command}", flush=True)
    args = ["./gradlew", "--no-daemon", "runServer", f"-PnativeServerDirectory={WORLD.relative_to(ROOT)}"]
    if SHRINE:
        args += ["-PnativeSlashBlade", "-PnativeShrineVerification"]
    else:
        args += ["-PnativeGameplayVerification"]
    if crash_stage is not None:
        args += [f"-PnativeEscrowCrash={crash_stage}"]
    proc = subprocess.Popen(args, cwd=ROOT,
        stdin=subprocess.DEVNULL, stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
        text=True, bufsize=1, start_new_session=True)

    def reader():
        for line in proc.stdout:
            print(line, end="", flush=True)
            output.put(line)
        output.put(None)

    reading = threading.Thread(target=reader, daemon=True)
    reading.start()
    success = False
    try:
        deadline = time.monotonic() + 330
        loaded = ready = False
        while time.monotonic() < deadline:
            try:
                line = output.get(timeout=.5)
            except queue.Empty:
                if proc.poll() is not None:
                    raise RuntimeError("Server exited during startup")
                continue
            if line is None:
                raise RuntimeError("Server output closed during startup")
            if "Contract Blade native development build loaded" in line:
                loaded = True
            if "Done (" in line and "For help" in line:
                ready = True
                break
            if "Crash report saved" in line or "Failed to start the minecraft server" in line:
                raise RuntimeError("Server startup crash")
        if not loaded or not ready:
            raise RuntimeError("Native NeoForge + TLM startup failed")
        try:
            rcon_command(command)
        except OSError:
            # A boundary can halt the JVM before RCON sends the reply. The exact halt and exit are checked below.
            if crash_stage is None:
                raise
        else:
            print("PORT_NATIVE_COMMAND_ACK: " + command, flush=True)
        missing = set(markers)
        deadline = time.monotonic() + 120
        while missing and time.monotonic() < deadline:
            try:
                line = output.get(timeout=.5)
            except queue.Empty:
                if proc.poll() is not None:
                    break
                continue
            if line is None:
                break
            if "PORT_NATIVE_TLM_ROUNDTRIP_FAIL" in line or "PORT_NATIVE_RESTART_FAIL" in line or "NATIVE_SHRINE_FAIL" in line:
                raise RuntimeError("Native verification failed")
            if command == "contractportverifyshrinerestart" and "NATIVE_BLACK_ESCROW_WAITING" in line:
                time.sleep(0.25)
                rcon_command(command)
            missing = {marker for marker in missing if marker not in line}
        if missing:
            raise RuntimeError("Missing verification markers: " + ", ".join(sorted(missing)))
        if crash_stage is not None:
            if proc.wait(timeout=90) == 0:
                raise RuntimeError("Crash fixture exited successfully")
            reading.join(timeout=5)
            if reading.is_alive():
                raise RuntimeError("Crash fixture output did not close")
            lines = []
            while not output.empty():
                lines.append(output.get_nowait() or "")
            if not any("non-zero exit value 86" in line for line in lines):
                raise RuntimeError("Crash fixture did not halt the real server JVM with exit 86")
            success = True
            print("PORT_NATIVE_ESCROW_ABRUPT_EXIT: " + crash_stage, flush=True)
            return
        # Explicit clean stop, not SIGTERM, before restarting the SAME world.
        try:
            rcon_command("stop")
        except OSError:
            # The server may close its RCON connection during shutdown.
            pass
        if proc.wait(timeout=90) != 0:
            raise RuntimeError("Native server did not exit cleanly")
        success = True
        print("PORT_NATIVE_CLEAN_STOP: " + command, flush=True)
    finally:
        if not success and proc.poll() is None:
            try:
                os.killpg(proc.pid, signal.SIGTERM)
                proc.wait(timeout=12)
            except (ProcessLookupError, subprocess.TimeoutExpired):
                try:
                    os.killpg(proc.pid, signal.SIGKILL)
                except ProcessLookupError:
                    pass

if CRASH:
    stages = (
        "source-durable", "intent-replace", "intent-renamed", "intent-durable", "capture-mutated", "capture-durable",
        "refund-mutated", "refund-durable", "receipt-replace", "receipt-renamed", "receipt-durable",
        "intent-write-failure", "receipt-write-failure", "unknown-marker", "returned-marker-rollback",
        "victory-replace", "victory-intent-durable", "victory-capture-intent", "victory-ledger-durable",
        "victory-contract-durable", "victory-stand-durable", "victory-receipt-durable",
        "claim-replace", "claim-intent-durable", "claim-stand-mutated", "claim-stand-durable",
        "claim-player-mutated", "claim-player-durable", "claim-receipt-durable", "claim-receipt-write-failure",
    )
    selection = os.environ.get("CONTRACT_PORT_ESCROW_STAGES")
    if selection is not None:
        wanted = selection.split(",")
        if not all(stage in stages for stage in wanted) or len(set(wanted)) != len(wanted):
            raise ValueError("Unknown or repeated escrow crash stage")
        stages = tuple(wanted)
    for stage in stages:
        WORLD = ROOT / "run" / ("native-escrow-crash-" + stage)
        if WORLD.exists():
            raise RuntimeError("Escrow crash matrix requires a fresh disposable directory: " + str(WORLD))
        configure_world(WORLD)
        boot_and_verify("contractportverifyshrine", {"NATIVE_BLACK_ESCROW_CRASH_HALT " + stage}, crash_stage=stage)
        markers = {"NATIVE_BLACK_ESCROW_CRASH_RECOVERY_PASS " + stage}
        if stage.startswith("claim-"):
            markers.add("NATIVE_BLACK_PICKUP_PASS " + stage)
        if stage == "victory-receipt-durable":
            markers.add("NATIVE_BLACK_SWORD_ART_PASS")
            markers.add("NATIVE_BLACK_PLAYER_COMBO_PASS")
            markers.add("NATIVE_BLACK_SWORD_GROWTH_PASS")
        if stage in ("unknown-marker", "returned-marker-rollback"):
            markers.add("NATIVE_BLACK_ESCROW_QUARANTINE_PASS " + stage)
        boot_and_verify("contractportverifyshrinerestart", markers)
        boot_and_verify("contractportverifyshrinerestart", {"NATIVE_BLACK_ESCROW_CRASH_REPLAY_PASS " + stage})
    print("PORT_NATIVE_ESCROW_CRASH_MATRIX_PASS: " + ", ".join(stages), flush=True)
    sys.exit(0)

configure_world(WORLD)
if SHRINE:
    boot_and_verify("contractportverifyshrine", {"NATIVE_SHRINE_PASS", "NATIVE_CONTRACT_INTAKE_PASS", "NATIVE_WHITE_FOX_TRANSFER_PASS", "NATIVE_WHITE_FOX_HELD_GROWTH_PASS", "NATIVE_PURIFYING_EDGE_PASS", "NATIVE_BLACK_ARENA_PASS", "NATIVE_BLACK_COMBO_PASS", "NATIVE_BLACK_BOSS_PASS", "NATIVE_BLACK_SHADOW_PASS", "NATIVE_BLACK_ESCROW_PREPARED"})
    boot_and_verify("contractportverifyshrinerestart", {"NATIVE_BLACK_ESCROW_RESTART_PASS"})
    boot_and_verify("contractportverifyshrinerestart", {"NATIVE_BLACK_ESCROW_SETTLED_PASS"})
    sys.exit(0)

boot_and_verify("contractportverify", {
    "PORT_NATIVE_TLM_ROUNDTRIP_PASS",
    "PORT_NATIVE_TLM_WORLD_TRANSFER_PASS",
    "PORT_NATIVE_CHANNEL_LIFECYCLE_PASS",
    "PORT_NATIVE_ULTIMATE_BAUBLES_PASS",
    "PORT_NATIVE_PLAYER_CARRIER_PASS", "NATIVE_FORMAL_ALTAR_PASS", "NATIVE_CONFIGURATION_PASS", "NATIVE_PROJECTION_PASS", "NATIVE_GUARD_PASS",
    "NATIVE_EMBLEM_PASS", "NATIVE_MANKA_PASS", "NATIVE_INTERIOR_PASS", "NATIVE_SHRINE_NO_SLASHBLADE_PASS",
    "PORT_NATIVE_RESTART_FIXTURE_PREPARED",
})
boot_and_verify("contractportverifyrestart", {"PORT_NATIVE_RESTART_PASS"})
print("PORT_NATIVE_ROUNDTRIP_READY: native transfer, channels, baubles and actual clean restart verified", flush=True)
