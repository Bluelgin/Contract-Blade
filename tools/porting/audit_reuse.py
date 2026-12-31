#!/usr/bin/env python3
"""Measure NeoForge production Java and optionally verify the exact Forge reuse inputs."""
import argparse
from collections import defaultdict
import json
from pathlib import Path
import subprocess

ROOT = Path(__file__).resolve().parents[2]
MANIFEST = ROOT / "tools/porting/forge_reuse_manifest.json"


def nonblank(text):
    return sum(bool(line.strip()) for line in text.splitlines())


def git_show(ref, path):
    return subprocess.check_output(["git", "show", f"{ref}:{path.relative_to(ROOT)}"], cwd=ROOT)


def production_java(folder):
    return {p: p.read_text(encoding="utf-8") for p in (ROOT / folder).rglob("*.java")}


def forge_sources():
    for group in json.loads(MANIFEST.read_text(encoding="utf-8")):
        original = group["sourcePackage"]
        native = group["targetPackage"]
        aliases = group.get("importLines", {})
        for name in group["files"]:
            source = ROOT / "src/main/java" / original.replace(".", "/") / name
            dest = Path(native.replace(".", "/")) / name
            if (ROOT / "src/port/java" / dest).exists():
                raise SystemExit(f"NeoForge keeps a second copy of {dest}")
            lines = source.read_text(encoding="utf-8").splitlines()
            declaration = f"package {original};"
            if lines.count(declaration) != 1 or any(line not in lines for line in aliases):
                raise SystemExit(f"Stale package/import mapping: {source.relative_to(ROOT)}")
            rewritten = [
                f"package {native};" + group.get("packageSuffix", "")
                if line == declaration else aliases.get(line, line)
                for line in lines
            ]
            yield source, dest, "\n".join(line for line in rewritten if line is not None) + "\n"


def stats(contents):
    return {"files": len(contents), "nonblank_lines": sum(map(nonblank, contents))}


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--verify-forge-ref", help="Verify the input bytes against an actual Forge checkout ref")
    p.add_argument("--verify-generated", action="store_true", help="Check every generated source after the Gradle build")
    p.add_argument("--json", action="store_true", help="Output counts and the full source inventory as JSON")
    args = p.parse_args()
    shared = production_java("src/shared/java")
    adapted = production_java("src/port/java")
    entries = list(forge_sources())
    destinations = {dest: text for _, dest, text in entries}
    if len(entries) != len(destinations):
        raise SystemExit("Duplicate generated destination")
    if args.verify_forge_ref:
        resolved = subprocess.check_output(
            ["git", "rev-parse", "--verify", args.verify_forge_ref + "^{commit}"],
            cwd=ROOT, text=True,
        ).strip()
        for source in set(shared) | {source for source, _, _ in entries}:
            if git_show(resolved, source) != source.read_bytes():
                raise SystemExit(f"Forge reference {resolved} differs: {source.relative_to(ROOT)}")
        if not args.json:
            print(f"All reused inputs match Forge commit {resolved}")
    if args.verify_generated:
        actual = production_java("platforms/neoforge-1.21.1/build/generated/nativePortSources")
        prefix = ROOT / "platforms/neoforge-1.21.1/build/generated/nativePortSources"
        if {path.relative_to(prefix): text for path, text in actual.items()} != destinations:
            raise SystemExit("Generated Java differs from the exact package/import mappings")
    counts = {
        "forge_generated": stats(destinations.values()),
        "shared_domain": stats(shared.values()),
        "neoforge_source": stats(adapted.values()),
    }
    counts["total"] = {
        kind: sum(group[kind] for group in counts.values())
        for kind in ("files", "nonblank_lines")
    }
    subdivisions = defaultdict(list)
    inventory = []
    for source, dest, text in entries:
        package = ".".join(dest.parts[3:-1])
        if package.startswith(("danmaku", "api.danmaku")) or (
            package == "client" and dest.name.startswith("Danmaku")
        ):
            package = "danmaku"
        elif package.startswith("interior"):
            package = "interior"
        subdivisions[package].append(text)
        inventory.append({
            "source": str(source.relative_to(ROOT)),
            "generated": str(dest),
            "nonblank_lines": nonblank(text),
        })
    result = {
        "counts": counts,
        "generated_subsystems": {key: stats(val) for key, val in sorted(subdivisions.items())},
        "generated_files": inventory,
        "shared_files": [str(p.relative_to(ROOT)) for p in sorted(shared)],
    }
    if args.json:
        print(json.dumps(result, indent=2))
    else:
        for label, group in {**counts, **result["generated_subsystems"]}.items():
            print(f"{label:24s} {group['files']:4d} files {group['nonblank_lines']:6d} nonblank lines")


if __name__ == "__main__":
    main()
