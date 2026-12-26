#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Stage fork-branded Android resources without changing source translations or license notices."""
from pathlib import Path
import shutil
import sys

source = Path("app/res")
dest = Path(sys.argv[1])
shutil.copytree(source, dest, dirs_exist_ok=True)
for p in dest.glob("values*/*.xml"):
    text = p.read_text(encoding="utf-8")
    # The upstream trademark notice is about the upstream project, not this fork.
    p.write_text("".join(line if 'name="about_trademark"' in line else
                         line.replace("iDroid", "AcePanel") for line in text.splitlines(keepends=True)),
                 encoding="utf-8")
