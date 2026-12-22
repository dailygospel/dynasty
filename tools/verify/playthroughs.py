#!/usr/bin/env python3
"""Plays the whole slice from the main menu to the last payment, each time in a new world, and reports crashes and dead ends.

    python3 tools/verify/playthroughs.py [seed ...]

Needs xvfb-run where there is no screen (TESTING.md section 4). Logs stay in build/playthroughs.
"""
import os
import re
import shutil
import subprocess
import sys
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
WORK = ROOT / "build/playthroughs"
RUN = ROOT / "dynasty-mod/build/run/clientGameTest"
LIMIT = 45 * 60


def play(seed):
    env = dict(os.environ, ALSOFT_DRIVERS="null")
    env["JAVA_TOOL_OPTIONS"] = f"{env.get('JAVA_TOOL_OPTIONS', '')} -Ddynasty.tour=wanderer -Dtour.fast=true -Dtour.seed={seed}".strip()
    command = ["./gradlew", ":dynasty-mod:runClientGameTest", "--console=plain"]
    if not env.get("DISPLAY"):
        env.update(SDL_VIDEO_FORCE_EGL="1", SDL_VIDEO_X11_FORCE_EGL="1", LIBGL_ALWAYS_SOFTWARE="1")
        command = ["xvfb-run", "-a", "-s", "-screen 0 1280x720x24", *command]
    log = WORK / f"seed-{seed}.log"
    began = time.time()
    with log.open("w") as out:
        try:
            code = subprocess.run(command, cwd=ROOT, env=env, stdin=subprocess.DEVNULL, stdout=out, stderr=subprocess.STDOUT, timeout=LIMIT).returncode
        except subprocess.TimeoutExpired:
            code = -1
    text = log.read_text(errors="replace")
    crashes = [p.name for p in (RUN / "crash-reports").glob("*.txt") if p.stat().st_mtime > began]
    # Whatever our own code complained about, even if the game went on.
    errors = [line for line in text.splitlines() if re.search(r"/(ERROR|FATAL)\]", line) and "dynasty" in line.lower()]
    # The next world wipes the pictures of this one.
    for shot in (RUN / "screenshots").glob("trouble-*.png"):
        shutil.copy(shot, WORK / f"seed-{seed}-{shot.name}")
    trouble = sorted(set(re.findall(r"AssertionError: .*", text)))
    ok = code == 0 and not crashes and not errors
    print(f"seed {seed}: {'played to the end' if ok else 'FAILED'} in {(time.time() - began) / 60:.1f} min, {len(crashes)} crashes, {len(errors)} errors", flush=True)
    for line in [*trouble[:3], *errors[:5], *(x for x in text.splitlines() if x.startswith("[tour]"))]:
        print("   ", line[:200], flush=True)
    return ok


def main():
    WORK.mkdir(parents=True, exist_ok=True)
    seeds = [int(a) for a in sys.argv[1:]] or [3, 11, 27, 58, 101]
    done = [play(s) for s in seeds]
    print(f"{sum(done)} of {len(done)} playthroughs reached the end")
    sys.exit(0 if all(done) else 1)


if __name__ == "__main__":
    main()
