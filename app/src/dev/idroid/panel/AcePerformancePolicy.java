// SPDX-License-Identifier: GPL-3.0-or-later

package dev.idroid.panel;

/** Phone-only SM8550 policy. Pure logic, so the thermal/rate decisions need no Android runtime. */
final class AcePerformancePolicy {
    private static final long COOL_MS = 30_000;
    static final long FOREGROUND_POLL_MS = 1_000;
    static final long FOREGROUND_MAX_AGE_MS = 2_500;

    static boolean matches(int sdk, String soc, String model, String device) {
        return sdk >= 36 && "SM8550".equalsIgnoreCase(soc)
                && ("PJA110".equalsIgnoreCase(model) || "OP5943L1".equalsIgnoreCase(device));
    }

    // Android thermal statuses: MODERATE=2, CRITICAL=4. Never bypass the system's limits.
    // Hold the low rate until 30 continuous seconds below MODERATE, not just a single callback.
    static final class ThermalGate {
        private boolean limited;
        private long coolSince = -1;

        int update(int status, long now) {
            if (status >= 2) {
                limited = true;
                coolSince = -1;
            } else if (limited) {
                if (coolSince < 0 || now < coolSince) coolSince = now;
                if (now - coolSince >= COOL_MS) limited = false;
            }
            return status >= 4 ? 30 : limited ? 60 : 120;
        }
    }

    static boolean freshHigh(int value, long ageMs) {
        return value == '1' && ageMs >= 0 && ageMs <= FOREGROUND_MAX_AGE_MS;
    }

    static int rate(int guestHz, int thermalCap, boolean adaptive, boolean high, boolean saver) {
        if (guestHz <= 0) return guestHz;
        int cap = thermalCap;
        if (saver || (adaptive && !high)) cap = Math.min(cap, 60);
        return Math.min(guestHz, cap);
    }

    private AcePerformancePolicy() {}
}
