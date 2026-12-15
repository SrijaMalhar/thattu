import numpy as np
from scipy.io import wavfile

from thattu_ml import SAMPLE_RATE, onsets, synth
from thattu_ml.dataset import load, read_wav


def recording(taps, total_ms=2000, seed=0):
    rng = np.random.default_rng(seed)
    audio = rng.normal(0, 0.002, SAMPLE_RATE * total_ms // 1000).astype(np.float32)
    for at_ms, tap in taps:
        start = SAMPLE_RATE * at_ms // 1000
        audio[start:start + len(tap)] += tap[: len(audio) - start]
    return audio


def test_detects_each_tap_once():
    audio = recording([(300, synth.solid()), (900, synth.hollow(length_ms=200)), (1500, synth.solid(0.2))])
    found = onsets.detect(audio, SAMPLE_RATE)
    expected = [SAMPLE_RATE * ms // 1000 for ms in (300, 900, 1500)]
    assert len(found) == 3
    assert all(abs(f - e) <= SAMPLE_RATE // 500 for f, e in zip(found, expected))


def test_quiet_audio_has_no_taps():
    assert onsets.detect(recording([]), SAMPLE_RATE) == []


def test_load_reads_labelled_folders(tmp_path):
    for label, maker in (("solid", synth.solid), ("hollow", synth.hollow)):
        (tmp_path / label).mkdir()
        audio = recording([(200, maker()), (700, maker()), (1200, maker())])
        wavfile.write(tmp_path / label / "r1.wav", SAMPLE_RATE, (audio * 32767).astype(np.int16))
    examples = load(tmp_path)
    assert len(examples) == 6
    assert sorted(e.label for e in examples) == [0, 0, 0, 1, 1, 1]


def test_read_wav_resamples_to_model_rate(tmp_path):
    wavfile.write(tmp_path / "a.wav", 16_000, np.zeros(16_000, dtype=np.int16))
    assert len(read_wav(tmp_path / "a.wav")) == SAMPLE_RATE
