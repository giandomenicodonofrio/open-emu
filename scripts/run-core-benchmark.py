#!/usr/bin/env python3
"""Run a synthetic fixture with bounded execution, and publish honest host-only metrics."""
import argparse
import json
import os
import pathlib
import re
import resource
import subprocess
import tempfile
import time

p = argparse.ArgumentParser()
p.add_argument("--system", required=True, choices=["gb","gbc","gba","nds","nes","snes","psp-bridge"])
p.add_argument("--frames", type=int, required=True)
p.add_argument("--timeout", type=int, default=120)
p.add_argument("--out", type=pathlib.Path, required=True)
p.add_argument("command", nargs=argparse.REMAINDER)
a = p.parse_args()
cmd = a.command[1:] if a.command[:1] == ["--"] else a.command
if not cmd or not 1 <= a.frames <= 10000 or not 1 <= a.timeout <= 300:
    p.error("invalid command, frame count or timeout")
expected = a.frames * (3 if a.system == "psp-bridge" else 1)
env = dict(os.environ, OPENEMU_STRESS_FRAMES=str(a.frames))
start = time.monotonic()
status = "failed"
rc = None
with tempfile.TemporaryFile() as output:
    try:
        proc = subprocess.run(cmd, env=env, stdout=output, stderr=subprocess.STDOUT, timeout=a.timeout)
        rc = proc.returncode
    except subprocess.TimeoutExpired:
        status = "timeout"
    output.seek(0, os.SEEK_END)
    output.seek(max(0, output.tell()-32768))
    tail = output.read().decode("utf-8", errors="replace")
elapsed = time.monotonic()-start
matches = re.findall(r"^OPENEMU_STRESS frames=(\d+) cpu_seconds=([0-9.]+)$",tail,re.MULTILINE)
frames, cpu = (int(matches[-1][0]), float(matches[-1][1])) if matches else (0, None)
if rc == 0 and frames == expected:
    status = "passed"
report = {"schema":1,"system":a.system,"fixture":"synthetic libretro callback (not PPSSPP gameplay)" if a.system=="psp-bridge" else "synthetic native ROM",
          "environment":"Linux host CI","revision":os.environ.get("GITHUB_SHA","local"),"status":status,"return_code":rc,
          "requested_extended_frames":expected,"completed_extended_frames":frames,"extended_cpu_seconds":cpu,
          "full_process_wall_seconds":round(elapsed,6),"peak_child_rss_kib":resource.getrusage(resource.RUSAGE_CHILDREN).ru_maxrss,
          "output_tail":tail}
a.out.mkdir(parents=True,exist_ok=True)
(a.out/(a.system+".json")).write_text(json.dumps(report,indent=2)+"\n")
print(tail,end="")
print(json.dumps({k:v for k,v in report.items() if k!="output_tail"},indent=2))
raise SystemExit(0 if status=="passed" else 1)
