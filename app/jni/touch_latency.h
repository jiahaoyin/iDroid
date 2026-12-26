// SPDX-License-Identifier: GPL-3.0-or-later
#pragma once
#include <stdint.h>
#include <string.h>

// Bounded, allocation-free input-to-next-presented-frame proxy. Caller serializes access.
// A subsequently submitted frame is not proof that iOS has consumed the input; do not call
// these measurements causal touch-to-photon latency.
enum { kTouchLatencyBins = 501, kTouchLatencySamples = 16 };
#define TOUCH_LATENCY_MAX_NS 500000000LL
#define TOUCH_LATENCY_INTERVAL_NS 250000000LL
struct TouchLatency {
  int64_t event, queued, last;
  unsigned samples, expired;
  unsigned bins[4][kTouchLatencyBins]; // event→queue, queue→submit, submit→glass, event→glass
};

static inline void touch_latency_input(struct TouchLatency* t, int64_t event, int64_t queued) {
  if (event <= 0 || queued < event || queued - event > TOUCH_LATENCY_MAX_NS) return;
  if (t->last && queued - t->last < TOUCH_LATENCY_INTERVAL_NS) return;
  if (t->queued) {
    if (queued - t->queued <= TOUCH_LATENCY_MAX_NS) return;
    ++t->expired;
  }
  t->event = event;
  t->queued = t->last = queued;
}

static inline int touch_latency_frame(struct TouchLatency* t, int64_t submit, int64_t latch, int64_t glass) {
  if (!t->queued || submit < t->queued || latch < submit || glass < latch) return 0;
  if (glass - t->event > TOUCH_LATENCY_MAX_NS) {
    t->queued = 0;
    ++t->expired;
    return 0;
  }
  int64_t times[] = {t->queued - t->event, submit - t->queued, glass - submit, glass - t->event};
  for (unsigned i = 0; i < 4; ++i) ++t->bins[i][times[i] / 1000000];
  t->queued = 0;
  return ++t->samples >= kTouchLatencySamples;
}

static inline unsigned touch_latency_percentile(const unsigned* bins, unsigned count, unsigned pct) {
  unsigned rank = (count * pct + 99) / 100, running = 0;
  if (!rank) return 0;
  for (unsigned i = 0; i < kTouchLatencyBins; ++i)
    if ((running += bins[i]) >= rank) return i;
  return kTouchLatencyBins - 1;
}

static inline void touch_latency_reset_window(struct TouchLatency* t) {
  t->samples = t->expired = 0;
  memset(t->bins, 0, sizeof t->bins);
}
