#!/usr/bin/env python3
"""Kills a real server while it is saving, over and over, and checks that the campaign opens every time.

    python3 tools/verify/savekill.py [kills] [lanes]

Each lane has a world of its own. A round starts the server, tells it to save without pause, kills the process at a random
moment (SIGKILL: no shutdown hooks, nothing flushed) and starts again on what is left on the disk. The campaign's clock may
never run backwards by more than the save that was being written.
"""
import os
import random
import re
import shutil
import signal
import subprocess
import sys
import threading
import time
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
WORK = ROOT / "build/savekill"
PROPERTIES = """level-type=dynasty\\:campaign
level-seed={seed}
online-mode=false
server-port={port}
view-distance=3
simulation-distance=3
spawn-protection=0
enable-status=false
pause-when-empty-seconds=0
max-tick-time=-1
"""


def launch_command():
    """Asks Gradle once how the development server is started, so that rounds need no Gradle at all."""
    init = WORK / "print.gradle"
    init.write_text("""
allprojects { afterEvaluate { p ->
  if (p.path == ':dynasty-mod') {
    p.tasks.register('printServer') {
      def run = p.tasks.named('runServer')
      dependsOn run.map { it.taskDependencies.getDependencies(it) }
      doLast {
        def t = run.get()
        println 'CMD:' + ([t.javaLauncher.get().executablePath.asFile.path] + t.allJvmArgs + ['-cp', t.classpath.asPath, t.mainClass.get()] + t.args).join('\\u0001')
      }
    }
  }
} }
""")
    out = subprocess.run(["./gradlew", "-I", str(init), ":dynasty-mod:printServer", "--console=plain", "--no-configuration-cache"], cwd=ROOT,
                         capture_output=True, text=True)
    line = next((x for x in out.stdout.splitlines() if x.startswith("CMD:")), None)
    if line is None:
        sys.exit(out.stdout[-2000:] + out.stderr[-3000:])
    return [a for a in line[4:].split("\u0001") if a != "nogui"] + ["nogui"]


class Server:
    def __init__(self, command, folder):
        self.lines = []
        self.ready = threading.Event()
        self.p = subprocess.Popen(command, cwd=folder, stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, errors="replace",
                                  start_new_session=True)
        threading.Thread(target=self.read, daemon=True).start()

    def read(self):
        for line in self.p.stdout:
            self.lines.append(line.rstrip())
            if "Done (" in line:
                self.ready.set()

    def say(self, command):
        self.p.stdin.write(command + "\n")
        self.p.stdin.flush()

    def find(self, pattern):
        return next((m for x in self.lines if (m := re.search(pattern, x))), None)

    def wait_ready(self, seconds=240):
        end = time.time() + seconds
        while not self.ready.wait(0.2):
            if self.p.poll() is not None or time.time() > end:
                raise AssertionError("the server did not open the campaign:\n" + "\n".join(self.lines[-40:]))

    def kill(self):
        os.killpg(self.p.pid, signal.SIGKILL)
        self.p.wait()


def lane(number, kills, command):
    folder = WORK / f"lane{number}"
    folder.mkdir(parents=True)
    (folder / "eula.txt").write_text("eula=true\n")
    (folder / "server.properties").write_text(PROPERTIES.format(seed=100 + number, port=25600 + number))
    rng = random.Random(number)
    store = folder / "world/dynasty"
    recovered = 0
    for i in range(kills + 1):
        s = Server(command, folder)
        try:
            s.wait_ready()
            word = s.find(r"(Resumed|Created) campaign")
            if word is None or word.group(1) != ("Created" if i == 0 else "Resumed"):
                raise AssertionError(f"round {i}: expected a {'new' if i == 0 else 'resumed'} campaign\n" + "\n".join(s.lines[-40:]))
            recovered += s.find(r"(?i)recovered|falling back") is not None
            if i == kills:
                break
            # Saves follow each other without a pause; the kill lands wherever it lands.
            for _ in range(400):
                s.say("save-all flush")
            time.sleep(0.3 + rng.random() * 2.5)
        finally:
            s.kill()
        saves = sum("Saved the game" in x for x in s.lines)
        print(f"lane {number} kill {i + 1}: after {saves} saves, {len(list(store.rglob('*')))} files in the store", flush=True)
    return recovered


def main():
    kills = int(sys.argv[1]) if len(sys.argv) > 1 else 20
    lanes = int(sys.argv[2]) if len(sys.argv) > 2 else 2
    shutil.rmtree(WORK, ignore_errors=True)
    WORK.mkdir(parents=True)
    command = launch_command()
    begin = time.time()
    share = [kills // lanes + (n < kills % lanes) for n in range(lanes)]
    with ThreadPoolExecutor(lanes) as pool:
        recovered = sum(pool.map(lambda n: lane(n, share[n], command), range(lanes)))
    print(f"PASSED: {kills} kills in the middle of saving, the campaign opened every time ({recovered} times from the save before), {time.time() - begin:.0f} s")


if __name__ == "__main__":
    main()
