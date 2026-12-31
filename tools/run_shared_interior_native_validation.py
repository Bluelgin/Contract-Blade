#!/usr/bin/env python3
"""Dedicated Forge + TLM shared-interior/restart fixture, never a player save."""
import argparse
import os
from pathlib import Path
import secrets
import signal
import socket
import subprocess
import time

from rcon_command import encode_packet, receive_packet

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--gradle", default="gradle")
parser.add_argument("--output", required=True, type=Path)
parser.add_argument("--offline", action="store_true")
args = parser.parse_args()
root = Path(__file__).resolve().parents[1]
out = args.output.resolve()
out.mkdir(parents=True, exist_ok=False)
world = out / "server"
world.mkdir()
with socket.socket() as reserve:
    reserve.bind(("127.0.0.1", 0))
    port = reserve.getsockname()[1]
password = secrets.token_hex(24)
(world / "eula.txt").write_text("eula=true\n", encoding="utf-8")
(world / "server.properties").write_text(
    "online-mode=false\nserver-ip=127.0.0.1\nserver-port=0\n"
    "level-type=minecraft:flat\ngenerate-structures=false\nview-distance=2\n"
    "simulation-distance=2\nspawn-protection=0\nmax-tick-time=-1\n"
    f"enable-rcon=true\nrcon.port={port}\nrcon.password={password}\n"
    "broadcast-rcon-to-ops=false\n",
    encoding="utf-8",
)
cmd = [args.gradle, "--no-daemon", "runServer", "-x", "downloadAssets",
       "-Pci=true", "-PtlmRuntimeTest=true", "-PcompatTest=vanilla",
       "-PhomeLifeTest=true", f"-PcompatRunDir={world}"]
if args.offline:
    cmd.append("--offline")


def rcon(command):
    with socket.create_connection(("127.0.0.1", port), timeout=3) as sock:
        sock.settimeout(120)
        sock.sendall(encode_packet(100, 3, password))
        request, _, _ = receive_packet(sock)
        if request != 100:
            raise RuntimeError("Local RCON authentication failed")
        sock.sendall(encode_packet(101, 2, command))
        request, _, response = receive_packet(sock)
        if request != 101:
            raise RuntimeError("Unexpected local RCON response")
        return response


def run_command(command, marker=None):
    response = rcon(command)
    print(f"{command}: {response}", flush=True)
    if marker and marker not in response:
        raise RuntimeError(f"Missing {marker}: {response}")
    if "_FAIL" in response:
        raise RuntimeError(response)
    return response


def boot(label, action):
    log_path = out / f"{label}.log"
    with log_path.open("w", encoding="utf-8") as log:
        proc = subprocess.Popen(cmd, cwd=root, stdout=log, stderr=subprocess.STDOUT,
                                start_new_session=os.name != "nt")
        try:
            deadline = time.monotonic() + 900
            # The fresh console file prevents accepting a previous boot's readiness.
            while time.monotonic() < deadline:
                if proc.poll() is not None:
                    raise RuntimeError(f"Server stopped before readiness; {log_path}")
                text = log_path.read_text(encoding="utf-8", errors="replace")
                if "Done (" in text and "For help" in text:
                    try:
                        rcon("list")
                        break
                    except OSError:
                        pass
                time.sleep(2)
            else:
                raise TimeoutError(f"Dedicated server not ready: {log_path}")
            action()
            run_command("save-all flush")
            # RCON can close while the server stops. A normal exit is still mandatory.
            try:
                rcon("stop")
            except OSError:
                pass
            if proc.wait(timeout=120) != 0:
                raise RuntimeError(f"Server stop failed: {log_path}")
        finally:
            if proc.poll() is None:
                if os.name != "nt":
                    os.killpg(proc.pid, signal.SIGTERM)
                else:
                    proc.terminate()
                try:
                    proc.wait(timeout=20)
                except subprocess.TimeoutExpired:
                    if os.name != "nt":
                        os.killpg(proc.pid, signal.SIGKILL)
                    else:
                        proc.kill()
                    proc.wait()


def prepare():
    run_command("validate-shared-interior", "SHARED_INTERIOR_NATIVE_PASS")
    run_command("validate-shared-restart-prepare", "SHARED_RESTART_PREPARED")


def verify():
    response = run_command("validate-shared-restart-verify")
    for _ in range(12):
        if "SHARED_RESTART_VERIFY_PASS" in response:
            return
        if "SHARED_RESTART_WAIT_READY" not in response:
            raise RuntimeError(f"Unexpected restart response: {response}")
        time.sleep(3)
        response = run_command("validate-shared-restart-retry")
    if "SHARED_RESTART_VERIFY_PASS" not in response:
        raise RuntimeError("Restart readiness retry limit exceeded")


boot("first-boot", prepare)
boot("restart", verify)
print("FORGE_SHARED_INTERIOR_RESTART_PASS", flush=True)
