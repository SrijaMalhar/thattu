import numpy as np
import pytest

from thattu_ml import SAMPLE_RATE, synth
from thattu_ml.features import extract


def features(tap, seed=0):
    window, onset = synth.with_noise(tap, np.random.default_rng(seed))
    return extract(window, SAMPLE_RATE, onset)


def test_hollow_rings_lower_and_longer():
    s = features(synth.solid())
    h = features(synth.hollow())
    assert h.centroid_hz < s.centroid_hz
    assert h.low_band_ratio > s.low_band_ratio
    assert h.decay_ms > 3 * s.decay_ms


def test_peak_frequency_matches_strongest_mode():
    assert features(synth.hollow()).peak_hz == pytest.approx(650, abs=40)
    assert features(synth.solid()).peak_hz == pytest.approx(2800, abs=40)


def test_clean_tap_has_high_snr_and_no_clipping():
    f = features(synth.solid(amp=0.5))
    assert f.snr_db > 30
    assert not f.clipped


def test_full_scale_tap_is_clipped():
    tap = np.clip(synth.solid(amp=0.5) * 4, -1, 1)
    assert features(tap).clipped


def test_onset_outside_window_is_rejected():
    with pytest.raises(ValueError):
        extract(np.zeros(10), SAMPLE_RATE, onset=10)


def test_vector_has_one_value_per_feature():
    assert features(synth.solid()).vector().shape == (4,)
