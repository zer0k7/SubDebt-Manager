"""Verify packaged ARM and emulator libraries and all 64-bit ELF load segments."""
from pathlib import Path
import re
import subprocess
import sys
import tempfile
import zipfile

with zipfile.ZipFile(sys.argv[1]) as apk, tempfile.TemporaryDirectory() as work:
    members = apk.namelist()
    for abi in ("arm64-v8a", "x86_64", "armeabi-v7a"):
        for name in ("libsubdebt_core.so", "libjnidispatch.so"):
            if members.count(f"lib/{abi}/{name}") != 1:
                raise SystemExit(f"Missing or duplicate {abi}/{name}")
    for name in members:
        if not re.fullmatch(r"lib/(arm64-v8a|x86_64)/[^/]+\.so", name):
            continue
        out = Path(work) / "library.so"
        out.write_bytes(apk.read(name))
        table = subprocess.check_output(["readelf", "-lW", out], text=True)
        values = [int(line.split()[-1], 0) for line in table.splitlines()
                  if line.strip().startswith("LOAD ")]
        print(name, values)
        if not values or min(values) < 16384:
            raise SystemExit(f"Bad LOAD alignment for {name}")
