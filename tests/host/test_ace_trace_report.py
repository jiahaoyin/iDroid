# SPDX-License-Identifier: GPL-3.0-or-later
import importlib.util
import pathlib
import unittest

spec = importlib.util.spec_from_file_location("report", pathlib.Path(__file__).resolve().parents[2] / "scripts/ace-trace-report.py")
report = importlib.util.module_from_spec(spec)
spec.loader.exec_module(report)


def sample(event=1000000000):
    t = lambda ms: event + ms * 1000000
    return [
        f"ACE_TRACE send event={event} queued={t(2)} start={t(3)} end={t(5)}",
        f"ACE_TRACE receive event={event} queued={t(2)} received={t(4)}",
        f"ACE_TRACE hid event={event} received={t(4)} enqueued={t(6)} admitted=1",
        f"ACE_TRACE gpu event={event} seq=7 swap=11 posted={t(10)} drawn={t(16)} buffer={t(15)} sent={t(17)}",
        f"ACE_TRACE present event={event} queued={t(2)} seq=7 submit={t(19)} ready={t(21)} latch={t(23)} glass={t(30)}",
    ]


class TraceReport(unittest.TestCase):
    def test_complete_and_deduplicated(self):
        lines = sample()
        result = report.summarize(lines + list(reversed(lines)) + [
            "the display: direct app link",
            "the display: authenticated relay fallback",
            "ACE_PHASE period_ns=16666666 valid=29 total=30 measured_ns=6000000 learned_ns=7000000",
        ])
        self.assertEqual(result["complete_samples"], 1)
        self.assertEqual(result["intervals"]["event_to_present_fence_proxy"]["p99_ms"], 30.0)
        self.assertEqual(result["coverage_percent"], 100.0)
        self.assertEqual(result["display_routes"]["direct"], 1)
        self.assertEqual(result["adaptive_phase"]["valid"], 29)

    def test_gaps_and_pre_input_swap(self):
        lines = sample()
        self.assertEqual(report.summarize(lines[:-1])["missing_by_stage"]["present"], 1)
        lines[3] = lines[3].replace("posted=1010000000", "posted=1005000000")
        self.assertEqual(report.summarize(lines)["complete_samples"], 0)

    def test_rejected_and_ambiguous(self):
        lines = sample()
        self.assertEqual(report.summarize(lines + [lines[0].replace("end=1005000000", "end=1006000000")])["invalid_by_reason"]["ambiguous"], 1)
        lines[2] = lines[2].replace("admitted=1", "admitted=0")
        self.assertEqual(report.summarize(lines)["invalid_by_reason"]["hid_not_admitted"], 1)

    def test_absence_is_not_zero_latency(self):
        result = report.summarize(["old log"])
        self.assertEqual(result["sampled_events"], 0)
        self.assertIsNone(result["coverage_percent"])
        self.assertEqual(result["intervals"], {})


if __name__ == "__main__":
    unittest.main()
