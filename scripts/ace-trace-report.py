#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Report sampled AcePanel pipeline intervals from a Settings log export (no coordinates).

The Android and guest-host stages use CLOCK_MONOTONIC. A traced subsequent frame can
still belong to an unrelated animation; this is not causal touch-to-photon latency.
Only complete, unambiguous, chronologically consistent samples contribute percentiles.
"""
import argparse
import collections
import json
import math
import re
import zipfile
from pathlib import Path

STAGES = ("send", "receive", "hid", "gpu", "present")
FILES = ("logcat.txt", "ikernel.log", "gpu-host.log")
FIELDS = {
    "send": ("event", "queued", "start", "end"),
    "receive": ("event", "queued", "received"),
    "hid": ("event", "received", "enqueued", "admitted"),
    "gpu": ("event", "seq", "swap", "posted", "drawn", "buffer", "sent"),
    "present": ("event", "queued", "seq", "submit", "ready", "latch", "glass"),
}
LIMIT = 32 * 1024 * 1024
MAX_NS = 500_000_000


def stats(values):
    values = sorted(values)
    return {"n": len(values), **{
        f"p{p}_ms": round(values[math.ceil(len(values) * p / 100) - 1] / 1e6, 3)
        if values else None for p in (50, 95, 99)}}


def summarize(lines):
    groups = collections.defaultdict(lambda: collections.defaultdict(set))
    missing, invalid = collections.Counter(), collections.Counter()
    route, phase = collections.Counter(), []
    durations = collections.defaultdict(list)
    for line in lines:
        if "the display: direct app link" in line:
            route["direct"] += 1
        elif "the display: authenticated relay fallback" in line:
            route["authenticated_relay_fallback"] += 1
        m = re.search(r"ACE_(TRACE (send|receive|hid|gpu|present)|PHASE) (.*)", line)
        if not m:
            continue
        vals = {k: int(v) for k, v in re.findall(r"([a-z_]+)=([0-9]{1,20})\b", m[3])}
        if m[1] == "PHASE":
            keys = ("period_ns", "valid", "total", "measured_ns", "learned_ns")
            if all(k in vals for k in keys) and vals["period_ns"] > 0 and 0 <= vals["valid"] <= vals["total"]:
                phase.append({k: vals[k] for k in keys})
            continue
        stage = m[2]
        if all(k in vals for k in FIELDS[stage]) and vals["event"] > 0:
            groups[vals["event"]][stage].add(tuple(vals[k] for k in FIELDS[stage]))
    complete = 0
    for event, records in groups.items():
        absent = [s for s in STAGES if not records[s]]
        for stage in absent:
            missing[stage] += 1
        if absent:
            continue
        if any(len(records[s]) != 1 for s in STAGES):
            invalid["ambiguous"] += 1
            continue
        s, r, h, g, p = ({k: v for k, v in zip(FIELDS[name], next(iter(records[name])))}
                         for name in STAGES)
        if h["admitted"] != 1:
            invalid["hid_not_admitted"] += 1
            continue
        if not (s["queued"] == r["queued"] == p["queued"] and r["received"] == h["received"]
                and g["seq"] == p["seq"] and g["swap"] > 0):
            invalid["correlation"] += 1
            continue
        # The receiver can run before the writer returns. Draw observation may be after
        # buffer queueing, and its absence is expected; don't fabricate a draw interval.
        chain = (event, s["queued"], s["start"], r["received"], h["enqueued"],
                 g["posted"], g["buffer"], g["sent"], p["submit"], p["latch"], p["glass"])
        if (not all(a <= b for a, b in zip(chain, chain[1:])) or p["glass"] - event > MAX_NS
                or s["end"] < s["start"] or s["end"] - event > MAX_NS
                or not p["submit"] <= p["ready"] <= p["glass"]):
            invalid["clock_order_or_missing_fence"] += 1
            continue
        complete += 1
        for name, a, b in (
            ("event_to_queue", event, s["queued"]),
            ("queue_to_send", s["queued"], s["start"]),
            ("socket_send_duration", s["start"], s["end"]),
            ("send_start_to_receive", s["start"], r["received"]),
            ("receive_to_hid_admission", r["received"], h["enqueued"]),
            ("hid_to_next_swap_post", h["enqueued"], g["posted"]),
            ("swap_post_to_buffer", g["posted"], g["buffer"]),
            ("buffer_to_gpu_host_send", g["buffer"], g["sent"]),
            ("gpu_host_send_to_android_submit", g["sent"], p["submit"]),
            ("submit_to_observed_ready", p["submit"], p["ready"]),
            ("submit_to_latch", p["submit"], p["latch"]),
            ("latch_to_present_fence", p["latch"], p["glass"]),
            ("event_to_present_fence_proxy", event, p["glass"]),
        ):
            durations[name].append(b-a)
        if g["posted"] <= g["drawn"] <= g["sent"]:
            durations["swap_post_to_draw_observation"].append(g["drawn"]-g["posted"])
    return {
        "definition": "Event to later eligible frame's present fence; not causal touch-to-photon.",
        "sampled_events": len(groups), "complete_samples": complete,
        "coverage_percent": round(100 * complete / len(groups), 1) if groups else None,
        "missing_by_stage": dict(missing), "invalid_by_reason": dict(invalid),
        "intervals": {k: stats(v) for k, v in durations.items()},
        "display_routes": dict(route),
        "adaptive_phase": {"windows": len(phase), "valid": sum(p["valid"] for p in phase),
                           "total": sum(p["total"] for p in phase),
                           "last_window": phase[-1] if phase else None},
    }


def lines_from(path):
    if zipfile.is_zipfile(path):
        with zipfile.ZipFile(path) as z:
            for name in FILES:
                members = [i for i in z.infolist() if i.filename == name]
                if len(members) > 1:
                    raise ValueError(f"Duplicate {name}")
                if members:
                    if members[0].file_size > LIMIT:
                        raise ValueError(f"Log too large: {name}")
                    yield from z.read(members[0]).decode("utf-8", errors="replace").splitlines()
    else:
        for name in FILES:
            log = path / name
            if log.is_file():
                if log.stat().st_size > LIMIT:
                    raise ValueError(f"Log too large: {name}")
                yield from log.read_text(encoding="utf-8", errors="replace").splitlines()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("export", type=Path, help="Settings log ZIP or directory")
    args = parser.parse_args()
    if not args.export.is_dir() and not zipfile.is_zipfile(args.export):
        parser.error("expected a ZIP or directory")
    print(json.dumps(summarize(lines_from(args.export)), indent=2))


if __name__ == "__main__":
    main()
