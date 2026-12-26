# Ace 2 Pro / SM8550 performance profile

This fork adds a narrow profile for the phone guest on Android 16+ where
`Build.SOC_MODEL` is SM8550 and `Build.MODEL` is PJA110 or `Build.DEVICE` is OP5943L1.
Other devices retain their previous refresh selection and runtime policy. No root,
kernel replacements, thermal bypass, overclocking, or firmware changes are required.

## Refresh choices (Settings → Display → Refresh rate)

| Choice | Guest boot ceiling | Runtime panel/host policy |
| --- | --- | --- |
| 60 Hz (recommended; default on the matched device when no setting was saved) | 60 | 60; 30 in critical thermal state |
| Adaptive 60/120 Hz (experimental) | Up to 120, subject to Android and GPU floor | 60 normally; up to 120 in Safari or Photos while cool and focused |
| Auto | Android-allowed rate | Up to the guest rate and 120 on the matched device; thermal and saver limits apply |
| 30 Hz | 30 | 30 |

Explicitly saved refresh modes are preserved. Restart the guest after changing
the setting. A fixed 60 Hz session also reduces guest-side animation work;
adaptive mode starts the guest with a high ceiling and controls its host
presentation pacing, **not** the internal guest display-link clock. It can
still consume more power than fixed 60 Hz. 120 is an upper bound, not a
guarantee of app support, rendered FPS, or physical scanout.

The adaptive option queries only the two initial high-refresh candidates
(Safari and Photos). The guest's existing quick-action service answers using
one eligibility bit, not a bundle identifier or an app history. The Android
side polls at most once per second only in an interactive, cool, high-ceiling
guest; I/O is off the touch/UI thread. Unknown, failed, stale, or unavailable
answers fall back to 60. Foreground detection is sampled and can lag a
transition; an overlay over a high-rate app can still be treated as eligible.
Older guest helpers that do not answer also fall back to 60.

Android MODERATE/SEVERE thermals cap the request at 60; CRITICAL and above
cap it at 30. High refresh is restored only after 30 continuous seconds
below MODERATE. Battery saver also caps at 60. The lower physical rate or
the explicit host pacing cap wins, even if ColorOS keeps the panel's
physical mode at 120. Android thermal management always remains active.

## ADPF and rendering

For this device's bundled Turnip path, the host selects
`--balanced-frame-hints`: up to 12 host threads and 8 guest threads, ranked
using the existing compositor, reporting, vGPU and shell/app priorities.
The deadline is 7/8 of the effective frame period (about 14.58 ms at 60 Hz
and 7.29 ms at 120 Hz), rather than 3/4. The real work duration still goes
to Android's performance hint service. Existing service refusal handling,
thread eviction and actual work accounting stay in place. This is a
measurement-driven hypothesis, not a measured power saving. It may also
reduce peak performance; compare with `--full-frame-hints` in the host
arguments if a sustained workload is slower.

The existing Turnip Vulkan driver, cached in-place IOSurfaces,
AHardwareBuffer fence-based presentation and vendor GPU driver interface
remain intact. No kernel passthrough or additional driver is necessary for
this path. Keep safe compression and the existing CPU affinity policy.
The OEM kernel and device tree describe the Android host; they cannot
serve as a guest GPU driver, and their public branch is not necessarily
ABI-matched to the installed ColorOS kernel.

## Verify on the device before enabling further experiments

Use the same brightness, resolution, Android power mode and ambient
conditions; unplug power; start each comparison with similar thermal state.
Do not disable Android thermal controls.

1. Baseline and new profile: use fixed 60, with the same workload (Home
   Screen swipes, app opening/closing, scrolling in Safari/Photos). Record
   at least three repeated runs and one sustained 15-minute run.
2. Enable the existing performance overlay. Compare delivery FPS,
   requested Hz and physical mode. Export logs through Settings after
   each run. Inspect `AcePerformance`, `frame hint:`, `the display: live
   refresh`, and display frame delivery summaries. The host's "live
   refresh" now means its effective presentation pacing period where
   the explicit profile applies, not an independent physical panel measurement.
3. Fixed 60 target: during sustained animation, aim for approximately 60
   delivered FPS with consistent ~16.67 ms frame spacing; evaluate frame
   deadline misses, P95/P99 and touch latency separately. For adaptive
   testing, repeat with eligible apps and cool conditions, then verify
   fallback in the Home Screen and on battery saver. 120 Hz requires
   ~8.33 ms frame spacing. Do not count idle frames against animation FPS.
4. Compare power/energy over matched workloads (external USB power meter
   or device battery charge/current telemetry, accounting for charging),
   thermal state and CPU frequencies. A single charging-state snapshot
   cannot establish battery consumption.

Optional **one-variable-at-a-time** A/B experiments (not default):

- `gpu-host.args` one argument per line: `--full-frame-hints` restores
  upstream hint aggressiveness. Remove it to return to balanced hints.
- The already-supported `--env` / `IDROID_DISPLAY_DIRECT=1` removes the
  relay hop. It is not default because a live parent with direct setup
  failures retries that transport rather than immediately falling back.
  Check for the direct app link in the GPU log; remove both lines if
  boot/presentation regresses. See [GPU documentation](../gpu/README.md).
- `ikernel.args`: `--adaptive-phase` is an existing Android deadline
  feedback experiment; compare frame phase/latency and visual artifacts,
  then remove the flag if worse. Do not change Vulkan compression or
  driver simultaneously. See [development documentation](development.md).
- If unused, separately measure optional background features (for example
  wireless CarPlay) using their existing documented switches. Avoid
  disabling unrelated functionality by default.

No user log archives or device data are included in this branch.

## Tests

`tests/android/AcePerformancePolicyTest.java` covers device scope,
thermal hysteresis, saver/guest ceilings and stale foreground results.
`tests/host/framehinttest.cpp` covers capped ADPF sessions, target updates,
critical thread priorities and existing fallbacks. `displayrefreshtest.cpp`
covers the explicit policy period and existing display-release pacing.
An actual Android/guest build and physical measurements are still required.
