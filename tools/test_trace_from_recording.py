"""Tests for trace_from_recording.py. Run with: python3 -m unittest discover -s tools"""

import json
import pathlib
import tempfile
import unittest
import zipfile

import trace_from_recording as tool


def recorded_frame(index: int, **more: object) -> dict:
    return {
        "frame": index + 40,
        "timeSec": 5.0 + index * 0.1,
        "timestampNs": 987_000_000_000 + index * 100_000_000,
        "dtSeconds": 0.1,
        "phase": "Grandma's garden",
        "trackingState": "GYRO_3DOF",
        "imuYawDeg": index * 1.5,
        "imuPitchDeg": 0.0,
        "arYawDeg": index * 1.5,
        "arPitchDeg": 0.0,
        "wasSlerpBlended": False,
        **more,
    }


def recording(frames: list) -> dict:
    return {"description": "A note about a home at 52.34567", "fps": 10, "frames": frames, "latitude": 52.34567}


class TraceFromRecordingTest(unittest.TestCase):
    def trace(self, frames: list, says: str = "The tent slides left") -> dict:
        return tool.safe_trace(recording(frames), says, 0.0, float("inf"))

    def test_only_the_motion_is_kept(self) -> None:
        frames = [recorded_frame(index, latitude=52.34567, note="Hidden name") for index in range(3)]
        text = json.dumps(self.trace(frames))
        for secret in ("52.34", "latitude", "Hidden", "Grandma", "home", "987"):
            self.assertNotIn(secret, text)
        self.assertIn("The tent slides left", text)

    def test_time_starts_at_zero(self) -> None:
        frames = self.trace([recorded_frame(index) for index in range(3)])["frames"]
        self.assertEqual([0, 1, 2], [frame["frame"] for frame in frames])
        self.assertEqual([0.0, 0.1, 0.2], [frame["timeSec"] for frame in frames])
        self.assertEqual([0, 100_000_000, 200_000_000], [frame["timestampNs"] for frame in frames])

    def test_a_repeated_frame_is_left_out(self) -> None:
        frames = [recorded_frame(0), recorded_frame(0), recorded_frame(1)]
        self.assertEqual(2, self.trace(frames)["frameCount"])

    def test_a_place_in_the_description_is_refused(self) -> None:
        with self.assertRaises(tool.NotSafe):
            self.trace([recorded_frame(0), recorded_frame(1)], says="It went wrong at 52.34567")

    def test_an_unknown_tracking_state_is_refused(self) -> None:
        with self.assertRaises(tool.NotSafe):
            self.trace([recorded_frame(0), recorded_frame(1, trackingState="at 52.34567")])

    def test_only_the_trace_is_read_from_the_file(self) -> None:
        with tempfile.TemporaryDirectory() as folder:
            path = pathlib.Path(folder) / "capture.zip"
            with zipfile.ZipFile(path, "w") as made:
                made.writestr("camera.webm", b"not read")
                made.writestr("sensor_trace.json", json.dumps(recording([recorded_frame(0)])))
            self.assertEqual(1, len(tool.read_recording(path)["frames"]))


if __name__ == "__main__":
    unittest.main()
