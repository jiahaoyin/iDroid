#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
set -euo pipefail
cd "$(dirname "$0")/.."
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
for test in framepacetest framehinttest displayrefreshtest panelreadtest swapimagestest displaysockettest; do
  "${CXX:-g++}" -std=gnu++20 -O2 -pthread "tests/host/$test.cpp" -o "$out/$test"
  "$out/$test"
done
python3 tests/host/test_link_numbers.py
python3 tests/host/test_ace_trace_report.py
python3 tests/host/test_ace_display_relay.py
javac --release 8 -encoding UTF-8 -d "$out" \
  app/src/dev/idroid/panel/{PanelOutbox,PanelOutput,AcePerformancePolicy,ThermalSnapshot,UpdateSite,UpdateFeed}.java \
  tests/host/{PanelOutbox,PanelOutput}Test.java \
  tests/android/{AcePerformancePolicy,ThermalSnapshot,UpdateSite,UpdateFeed}Test.java
for test in PanelOutbox PanelOutput AcePerformancePolicy ThermalSnapshot UpdateSite UpdateFeed; do
  java -cp "$out" "dev.idroid.panel.${test}Test"
done
