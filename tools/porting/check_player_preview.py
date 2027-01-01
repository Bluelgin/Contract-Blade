#!/usr/bin/env python3
"""Verify the player-preview artifact metadata, license boundary and compiled isolation."""
import argparse, hashlib, io, json, subprocess, sys, tomllib, zipfile
import re
from pathlib import Path
parser = argparse.ArgumentParser()
parser.add_argument("jar", type=Path)
parser.add_argument("--javap", default="javap")
a = parser.parse_args()
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from validate_release_readiness import class_references
with zipfile.ZipFile(a.jar) as z:
    n=set(z.namelist())
    t=tomllib.loads(z.read("META-INF/neoforge.mods.toml").decode())
    m=next(x for x in t["mods"] if x["modId"]=="maid_weapon")
    assert m["version"]=="1.2.2-beta.1",m
    assert "Beta" in m["displayName"] and "new worlds only" in m["description"]
    assert "DEV-INCOMPLETE" not in m["displayName"] and "NOT FOR PLAY" not in m["description"]
    assert "META-INF/mods.toml" not in n and "LICENSE_maid_weapon" in n
    assert "licenses/fox_models/LICENSE-CC-BY-NC-SA-4.0.txt" in n
    assert "Contract-Blade-Build-Profile: player-preview" in z.read("META-INF/MANIFEST.MF").decode()
    assert all(not x.endswith(".jar") for x in n)
    assert all(not x.startswith(("com/tacz/","mods/flammpfeil/","com/github/tartaricacid/","com/maidweapon/forge/")) for x in n)
    assert not any("epicbattle_j_" in x or x.startswith("licenses/black_fox_music/") for x in n)
    assert not any(x.startswith(("assets/maid_weapon_port_probe/","data/maid_weapon_port_probe/")) for x in n)
    forbidden = re.compile(r"(?:Verification|NativeTlmRoundTripCommand|ProbeItems|TlmApiProbe|ProbeContractCarrierItem|ProbeSpiritCrystalItem|NativeAbilityService)(?:\$[^/]*)?\.class$")
    assert not any(forbidden.search(x) for x in n)
    # Reject references to excluded classes, including array/field/method descriptors;
    # every retained internal class dependency must remain present.
    for name in n:
        if not name.endswith(".class"): continue
        data=z.read(name)
        refs=class_references(data) | {x.decode() for x in re.findall(rb"L(com/maidweapon/[A-Za-z0-9_/$]+);", data)}
        missing={ref+".class" for ref in refs if ref.startswith("com/maidweapon/") and ref+".class" not in n}
        assert not missing,(name,sorted(missing))
    assert "modelpacks/contract-fox-1.0.1.zip" in n
    with zipfile.ZipFile(io.BytesIO(z.read("modelpacks/contract-fox-1.0.1.zip"))) as models:
        assert {x["model_id"] for x in json.loads(models.read("assets/contract_fox/maid_model.json"))["model_list"]}=={"contract_fox:fox_white","contract_fox:fox_black"}
    for x in t["mixins"]:
        config=json.loads(z.read(x["config"]))
        for cls in config.get("mixins",[])+config.get("client",[])+config.get("server",[]):
            assert (config["package"]+"."+cls).replace(".","/")+".class" in n
profile=subprocess.check_output([a.javap,"-constants","-c","-cp",str(a.jar),"com.maidweapon.port.NativeBuildProfile"],text=True)
assert "DEVELOPMENT = false" in profile and "Boolean.getBoolean" not in profile and "System.getProperty" not in profile,profile
print("NEO_PLAYER_PREVIEW_ARTIFACT_PASS",hashlib.sha256(a.jar.read_bytes()).hexdigest(),a.jar.stat().st_size)
