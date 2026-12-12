#!/usr/bin/env python3
"""Render the sheathe motif from credited rift Foley already distributed in the port."""
import argparse
import subprocess
from pathlib import Path

def mix(source: Path, destination: Path) -> None:
    destination.mkdir(parents=True,exist_ok=True)
    trace = source/"ritual/trace.ogg"
    stable = source/"ritual/stable.ogg"
    sever = source/"battle/sever.ogg"
    def render(target, files, graph):
        args = ["ffmpeg","-v","error","-y"]
        for file in files: args.extend(["-i",str(file)])
        args.extend(["-filter_complex",graph,"-map","[out]","-ac","1","-ar","48000","-c:a","libvorbis","-q:a","4",str(destination/target)])
        subprocess.run(args,check=True)
    # Two related metallic clicks; the second softly echoes the first.
    motif = ("[0:a]highpass=f=320,lowpass=f=5800,atrim=0:0.42,asetpts=PTS-STARTPTS,asplit=2[a][b];"
             "[a]volume=5.4[first];[b]volume=2.0,adelay=108[echo];"
             "[first][echo]amix=inputs=2:normalize=0,alimiter=limit=0.85:level=false,afade=t=out:st=0.40:d=0.12")
    render("sheathe.ogg",[trace],motif+"[out]")
    render("tether.ogg",[sever],"[0:a]lowpass=f=3800,atrim=0:0.74,volume=0.62,afade=t=out:st=0.58:d=0.16[out]")
    render("rescue.ogg",[trace,stable],motif+"[click];[1:a]highpass=f=230,volume=2.6,adelay=135[chime];"
           "[click][chime]amix=inputs=2:normalize=0,alimiter=limit=0.85:level=false[out]")

if __name__ == "__main__":
    p=argparse.ArgumentParser()
    default=Path("src/port/resources/assets/maid_weapon/sounds/black_fox")
    p.add_argument("--source",type=Path,default=default)
    p.add_argument("--destination",type=Path,default=default/"second_draw")
    a=p.parse_args()
    mix(a.source,a.destination)
