#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Decode a repository Actions secret into a protected temporary directory and pin the cert."""
import base64
import hashlib
import io
import os
from pathlib import Path
import re
import subprocess
import sys
import zipfile

PIN = Path(__file__).with_name("ace-signing.sha256").read_text().strip()
os.umask(0o077)
try:
    raw = os.environ.pop("ACE_SIGNING_BUNDLE")
    payload = base64.b64decode(raw.strip(), validate=True)
    if len(payload) > 48 * 1024:
        raise ValueError("oversized bundle")
    out = Path(sys.argv[1])
    out.mkdir(mode=0o700, parents=True, exist_ok=False)
    with zipfile.ZipFile(io.BytesIO(payload)) as archive:
        if sorted(archive.namelist()) != ["password", "release.jks"]:
            raise ValueError("unexpected bundle contents")
        if sum(info.file_size for info in archive.infolist()) > 64 * 1024:
            raise ValueError("oversized entries")
        for name in ("password", "release.jks"):
            (out / name).write_bytes(archive.read(name))
    pw = (out / "password").read_text().strip()
    if not re.fullmatch(r"[0-9a-f]{64}", pw):
        raise ValueError("invalid password format")
    env = dict(os.environ, ACE_SIGNING_PASSWORD=pw)
    cert = subprocess.run(
        ["keytool", "-exportcert", "-keystore", str(out / "release.jks"),
         "-storepass:env", "ACE_SIGNING_PASSWORD", "-alias", "ace-release"],
        check=True, capture_output=True, env=env).stdout
    if hashlib.sha256(cert).hexdigest() != PIN:
        raise ValueError("signing certificate does not match the pinned certificate")
except Exception:
    # Never print a secret, decoded value or credential-bearing command.
    sys.exit("Fixed signing unavailable or invalid. Configure ACE_SIGNING_BUNDLE with the original private backup.")
print("Fixed signing certificate verified.")
