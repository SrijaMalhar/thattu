"""The app saves tap recordings with core's WavFile; the trainer must read them back unchanged."""

from pathlib import Path

import numpy as np

from thattu_ml import SAMPLE_RATE, onsets
from thattu_ml.dataset import read_wav, taps_in

FIXTURE = Path(__file__).resolve().parents[2] / "core/src/test/resources/parity/taps.wav"


def fixture_audio():
    """Same formula as TapDatasetTest.fixtureAudio() in core."""
    i = np.arange(SAMPLE_RATE * 3 // 2)
    v = 0.002 * np.sin(2 * np.pi * 50 * i / SAMPLE_RATE)
    for at in (SAMPLE_RATE * 3 // 10, SAMPLE_RATE):
        t = (i - at) / SAMPLE_RATE
        v = v + np.where(t >= 0, 0.6 * np.exp(-np.clip(t, 0, None) / 0.004) * np.sin(2 * np.pi * 3000 * t), 0.0)
    return v.astype(np.float32)


def test_app_recording_reads_back_within_one_step():
    audio = read_wav(FIXTURE)
    assert audio.shape == (SAMPLE_RATE * 3 // 2,)
    assert np.max(np.abs(audio - fixture_audio())) <= 1.5 / 32767


def test_both_taps_in_an_app_recording_are_found():
    audio = read_wav(FIXTURE)
    assert len(onsets.detect(audio, SAMPLE_RATE)) == 2
    assert len(taps_in(audio)) == 2
