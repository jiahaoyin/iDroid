# SPDX-License-Identifier: GPL-3.0-or-later
"""Validate the authenticated fallback path used by the Ace GPU display profile."""
from pathlib import Path
import os
import shutil
import socket
import subprocess
import sys
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2]

@unittest.skipUnless(sys.platform.startswith("linux") and hasattr(socket, "SOCK_SEQPACKET"), "needs Linux Unix sockets")
class AuthenticatedRelay(unittest.TestCase):
    def test_valid_and_wrong_parent(self):
        cc = shutil.which("cc")
        if not cc:
            self.skipTest("no C compiler")
        with tempfile.TemporaryDirectory() as tmp:
            binary = Path(tmp) / "relay"
            subprocess.run([cc, "-D_GNU_SOURCE", "-std=c11", "-O2", str(ROOT / "tools/display-relay.c"),
                           "-o", str(binary)], check=True)
            try:
                server = socket.socket(socket.AF_UNIX, socket.SOCK_SEQPACKET)
            except PermissionError:
                self.skipTest("this sandbox blocks AF_UNIX SOCK_SEQPACKET")
            with server:
                server.settimeout(3)
                server.bind("\0acepanel-display")
                server.listen(2)
                for expected, valid in [(os.getpid() + 123456, False), (os.getpid(), True)]:
                    with _pair() as pair:
                        host, child = pair
                        host.settimeout(3)
                        proc = subprocess.Popen([str(binary), str(child.fileno()), str(expected)],
                                                pass_fds=(child.fileno(),))
                        child.close()
                        try:
                            app, _ = server.accept()
                            with app:
                                app.settimeout(3)
                                if valid:
                                    host.send(b"frame-link")
                                    self.assertEqual(app.recv(64), b"frame-link")
                                else:
                                    self.assertEqual(app.recv(64), b"")
                        finally:
                            host.close()
                            try:
                                self.assertIn(proc.wait(timeout=3), (0, 3) if valid else (3,))
                            except subprocess.TimeoutExpired:
                                proc.kill()
                                proc.wait()
                                raise

from contextlib import contextmanager
@contextmanager
def _pair():
    a, b = socket.socketpair(socket.AF_UNIX, socket.SOCK_SEQPACKET)
    try:
        yield a, b
    finally:
        a.close()
        b.close()

if __name__ == "__main__":
    unittest.main()
