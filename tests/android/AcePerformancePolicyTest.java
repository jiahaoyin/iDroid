// SPDX-License-Identifier: GPL-3.0-or-later

package dev.idroid.panel;

public final class AcePerformancePolicyTest {
    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    public static void main(String[] args) {
        check(AcePerformancePolicy.matches(36, "SM8550", "PJA110", "OP5943L1"), "Ace 2 Pro");
        check(!AcePerformancePolicy.matches(35, "SM8550", "PJA110", "OP5943L1"), "Android 15 unaffected");
        check(!AcePerformancePolicy.matches(36, "SM8650", "PJA110", "OP5943L1"), "other SoC unaffected");
        check(!AcePerformancePolicy.matches(36, "SM8550", "other", "other"), "other phone unaffected");
        AcePerformancePolicy.ThermalGate gate = new AcePerformancePolicy.ThermalGate();
        check(gate.update(0, 0) == 120, "cold");
        check(gate.update(2, 100) == 60, "moderate");
        check(gate.update(3, 200) == 60, "severe");
        check(gate.update(4, 300) == 30, "critical");
        check(gate.update(1, 400) == 60, "cooldown");
        check(gate.update(1, 30_399) == 60, "no early recovery");
        check(gate.update(2, 30_400) == 60, "heat interrupts cooldown");
        check(gate.update(0, 31_000) == 60, "new cooling interval");
        check(gate.update(0, 61_000) == 120, "recover after continuous cooldown");
        check(AcePerformancePolicy.rate(120, 120, true, false, false) == 60, "adaptive desktop");
        check(AcePerformancePolicy.rate(120, 120, true, true, false) == 120, "eligible app");
        check(AcePerformancePolicy.rate(60, 120, true, true, false) == 60, "guest ceiling");
        check(AcePerformancePolicy.rate(120, 60, true, true, false) == 60, "thermal beats app");
        check(AcePerformancePolicy.rate(120, 30, false, false, false) == 30, "critical beats Auto");
        check(AcePerformancePolicy.rate(120, 120, true, true, true) == 60, "battery saver");
        check(AcePerformancePolicy.freshHigh('1', 1000), "fresh eligibility");
        check(!AcePerformancePolicy.freshHigh('1', 2501), "stale eligibility");
        check(!AcePerformancePolicy.freshHigh('1', -1), "clock changed");
        check(!AcePerformancePolicy.freshHigh('0', 0), "unknown/noneligible");
        System.out.println("Ace 2 Pro performance policy: OK");
    }
}
