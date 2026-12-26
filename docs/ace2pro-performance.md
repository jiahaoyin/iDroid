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

## OEM Android 16 kernel and device-tree analysis

The reference is OnePlusOSS's `oneplus/sm8550_b_16.0.0_ace_2_pro` branch,
not an assumption that every SM8550 board has identical speed bins or that the
installed ColorOS kernel has the same ABI. The reviewed locations:

| Component | Source and relevant mechanism | AcePanel decision |
| --- | --- | --- |
| KGSL DVFS | [kgsl_pwrctrl.c](https://github.com/OnePlusOSS/android_kernel_modules_and_devicetree_oneplus_sm8550/blob/oneplus/sm8550_b_16.0.0_ace_2_pro/vendor/qcom/opensource/graphics-kernel/kgsl_pwrctrl.c), power-level adjustment, thermal/min/max constraints, bus vote before GPU clock transition | Read permitted clock and power-level nodes on export; don't override governor or force clocks. |
| Bandwidth | [kgsl_bus.c](https://github.com/OnePlusOSS/android_kernel_modules_and_devicetree_oneplus_sm8550/blob/oneplus/sm8550_b_16.0.0_ace_2_pro/vendor/qcom/opensource/graphics-kernel/kgsl_bus.c), average/instantaneous bandwidth (AB/IB) votes; default AB 25% of IB when applicable, DDR-type-specific tables and ICC paths | Keep zero-copy AHardwareBuffer, release fences and compression; reduce redundant frames instead of boosting DDR. |
| GPU/DDR coupling | [kgsl_pwrscale.c](https://github.com/OnePlusOSS/android_kernel_modules_and_devicetree_oneplus_sm8550/blob/oneplus/sm8550_b_16.0.0_ace_2_pro/vendor/qcom/opensource/graphics-kernel/kgsl_pwrscale.c), busy/total and RAM wait counters, GPU bus modulation and devfreq cooling; [adreno.c](https://github.com/OnePlusOSS/android_kernel_modules_and_devicetree_oneplus_sm8550/blob/oneplus/sm8550_b_16.0.0_ace_2_pro/vendor/qcom/opensource/graphics-kernel/adreno.c), device-tree power levels and interconnect votes | Treat GPU utilization/thermal/clock and memory votes together. A busmon current-frequency callback can return zero; do not report it as measured memory throughput. |
| Kalama GPU tree | [kalama-gpu.dtsi](https://github.com/OnePlusOSS/android_kernel_modules_and_devicetree_oneplus_sm8550/blob/oneplus/sm8550_b_16.0.0_ace_2_pro/vendor/qcom/proprietary/graphics-devicetree/gpu/kalama-gpu.dtsi), gen7-2, UBWC mode 4, GFX3D to EBI1, DDR vote table; [power levels](https://github.com/OnePlusOSS/android_kernel_modules_and_devicetree_oneplus_sm8550/blob/oneplus/sm8550_b_16.0.0_ace_2_pro/vendor/qcom/proprietary/graphics-devicetree/gpu/kalama-gpu-pwrlevels.dtsi) and [v2](https://github.com/OnePlusOSS/android_kernel_modules_and_devicetree_oneplus_sm8550/blob/oneplus/sm8550_b_16.0.0_ace_2_pro/vendor/qcom/proprietary/graphics-devicetree/gpu/kalama-v2-gpu-pwrlevels.dtsi) | Preserve supported UBWC/driver choice; the tables encode vote indices and variant frequencies, not a verified installed board's clocks or physical DDR throughput. |
| SoC interconnect/DCVS | [kalama.c](https://github.com/OnePlusOSS/android_kernel_oneplus_sm8550/blob/oneplus/sm8550_b_16.0.0_ace_2_pro/drivers/interconnect/qcom/kalama.c), [dcvs.c](https://github.com/OnePlusOSS/android_kernel_oneplus_sm8550/blob/oneplus/sm8550_b_16.0.0_ace_2_pro/drivers/soc/qcom/dcvs/dcvs.c), GFX/LLCC/EBI path and maximum aggregate path votes | Export only permitted `/sys/devices/system/cpu/bus_dcvs/{DDR,LLCC,L3,DDRQOS}/{cur_freq,hw_min_freq,hw_max_freq}` values, marked raw driver units/votes, not throughput. |
| Common devfreq | [devfreq.c](https://github.com/OnePlusOSS/android_kernel_common_oneplus_sm8550/blob/oneplus/sm8550_b_16.0.0_ace_2_pro/drivers/devfreq/devfreq.c), governor frequency selection and QoS limits | Use framework hints and policy caps; respect platform QoS and thermal constraints. |

The supplied baseline export showed severe thermal status at capture, the
bundled Turnip path, 60-to-120 host refresh transitions, broad ADPF thread
coverage (31 host / 56 total in the logged sample), and one active frame-delivery
window of 39 frames over 1.05 s. These are observations, not a controlled FPS or
power benchmark. KGSL counters were inaccessible in that export. No log archive,
device identifier or credentials are checked into this repository.

## Touch/frame trace and validation

Settings → Graphics → Ace input-to-present diagnostics enables sampled
tracing (at most four touch probes per second; reopen the guest after changing).
The monotonic event timestamp is shared by the panel writer, ikernel HID
admission and Android presentation. The GPU host records a bounded history of
confirmed swap-to-buffer associations. The display sends an optional `IDXT`
correlation record only for a sampled matching frame. No coordinates, extra
GPU flush, periodic sysfs poll or new display waiter are introduced.

`ACE_TRACE send` → `receive` → `hid` → `gpu` → `present` records
allow a timeline from Android input event through queue/socket, iOS HID
admission, next eligible swap post, buffer timestamp, host send, Android
submission, readiness, latch and present fence. Unknown or ambiguous swaps,
rejected HID events, mismatched clocks/sequences and missing fences are counted,
not imputed as zero latency. The readiness timestamp may reflect submission
rather than an actual later fence signal; it is not GPU execution time.
The result remains a subsequent-frame **proxy**, not proof of a UI response to
that touch or the moment photons reached the user.

Export logs via Settings, then run:

```sh
python3 scripts/ace-trace-report.py idroid-logs-*.zip
```

The report gives complete and missing sample counts, coverage, P50/P95/P99 for
valid intervals, actual logged direct/relay path, and `ACE_PHASE` feedback
windows with valid/total samples, measured latch lead and learned phase. For
true causal end-to-end timing, use a controlled visible response driven by a
physical touch, measured using a high-speed camera or photodiode. A lack of
trace coverage is a failed measurement, not evidence of low latency.

## Verify on the device

Use the same guest image, brightness, resolution, Android power mode and
ambient conditions; unplug power; start each comparison at a similar thermal
state. Keep system thermal management active.

1. Compare stock/baseline and Ace fixed 60 with identical home swipes,
   app launches and Safari/Photos scrolling. Run three repeats and a
   sustained 15-minute session; distinguish active animation from idle.
2. Test direct on vs off (restart): confirm actual direct connection or
   authenticated relay fallback from GPU logs. Test phase on vs off separately:
   verify usable feedback/learned lead, frame pacing, P95/P99 and artifacts.
3. In fixed 60, aim for stable ~16.67 ms frame delivery; adaptive 120
   requires ~8.33 ms during eligible app animation. Verify Home Screen returns
   to 60 and saver/thermal cap wins. Physical rate, frame delivery rate and
   guest animation rate are separate metrics.
4. Compare sustained energy and temperatures with tracing **off** (or equal
   tracing conditions for both runs), using an external power meter or matched
   battery telemetry with charging accounted for. A single export is not a
   power measurement.
5. Only after the above, A/B optional home-core affinity or
   `--full-frame-hints`. Keep Turnip, compression and all unrelated settings
   unchanged across the comparison.

Direct display and adaptive phase are enabled by default for the specifically
matched device, each independently reversible in Settings. Home-core affinity
remains disabled by default. Host, parser and JVM policy tests run before the
expensive APK build using `bash scripts/test-ace-performance.sh`.
The real direct path, phase behavior, sustained 60/120 and power changes
remain to be confirmed on the user's phone.

---

# AcePanel — OnePlus Ace 2 Pro performance profile

Target: OnePlus Ace 2 Pro (PJA110), Snapdragon 8 Gen 2 / SM8550, Adreno 740,
Android 16. Other devices retain ordinary defaults. CPU count and RAM alone
are not a guarantee of frame pacing. This is an application-side profile;
it does not flash partitions, install host kernel modules, change CPU/GPU
governors, bypass SELinux, or disable thermal limits.

## Rendering, input and power summary
- Default desktop target is 60 Hz (16.67 ms budget); the reviewed app allowlist
  can request up to 120 Hz (8.33 ms), subject to host display, thermal state and
  guest support. Use the refresh and graphics options to compare configurations.
- Try the permitted direct display socket with bounded retries; fall back to an
  authenticated same-UID relay if direct connection fails. This reduces one
  potential interprocess hop, not hardware GPU passthrough. Turnip (Vulkan) and
  the existing native-buffer/fence infrastructure remain the render paths.
- Adaptive display phase is enabled for the targeted hardware profile;
  optional home-core affinity remains off by default. Preserve normal thermal
  throttling and balanced Android performance hints.
- Touch diagnostics measure admitted input → a subsequent submitted/present-fenced
  frame. The percentiles are a bounded sampled pipeline proxy, not causal
  touch-to-photon timing or a display-panel latency measurement. No touch
  coordinates are collected. No continuous sysfs polling is introduced.
- Log export adds read-only, best-effort KGSL frequency, utilization, power
  levels, reset count, devfreq and CPU policy maxima, and reports unavailable
  values when Android denies access. These are useful for identifying
  clock throttling, GPU load and CPU scheduling limits.

OEM reference (public OnePlus Android 16 Ace 2 Pro release):
- [SM8550 modules/device tree, including QCOM graphics-kernel KGSL](https://github.com/OnePlusOSS/android_kernel_modules_and_devicetree_oneplus_sm8550/tree/oneplus/sm8550_b_16.0.0_ace_2_pro)
- [SM8550 kernel](https://github.com/OnePlusOSS/android_kernel_oneplus_sm8550)
- [Common kernel](https://github.com/OnePlusOSS/android_kernel_common_oneplus_sm8550)

These sources inform node names and device capabilities; no OEM modules or
device tree binaries are compiled into the APK. Their ABI may differ from the
installed ColorOS kernel. Access to GPU/display sysfs is not assumed.

## Identity and signed updates
Package: `io.aceidroid.oneplus`, visible name: AcePanel. The independent icon
and package avoid ambiguity with upstream iDroid. An existing upstream
install cannot be upgraded in place; install AcePanel separately. Guest data
and permissions may need recreation.

The owner repository uses the `ACE_SIGNING_BUNDLE` encrypted Actions secret
with the original private backup. Never commit the JKS or password. The public
certificate fingerprint is pinned in `scripts/ace-signing.sha256`; build
fails closed if the bundle is missing or the certificate differs.
The optimization branch publishes the prerelease `beta`, and `v*` tags
publish stable releases. The updater selects this repository and channel,
checks asset identity, and Android verifies the signature on install.
A private release repository would require separate authenticated download
design; no GitHub personal access token is embedded in the app.

## Device validation
Compare stock settings with Ace defaults and individual toggles, on the
same guest image, resolution, brightness and ambient conditions. Check
home scrolling and animations, app launches, Safari/Photos at 60/120 Hz,
idle and 15-minute interactive sessions. Export logs for present cadence,
touch proxy P50/P95/P99, GPU driver path/fallback, thermal status and
available KGSL counters. Actual 60/120 stability, battery difference and
touch-to-photon improvements require installed-device measurement.
