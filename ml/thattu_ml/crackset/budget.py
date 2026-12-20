"""Pricing and a hard budget cap, so every dollar of credit is spent on purpose.

Before each call the runner reserves a pessimistic estimate (full max_tokens of output). If that
reservation would cross the cap, the call is never made. After the call the reservation is settled
with the real cost: the gateway's own reported cost when it gives one, else tokens times the price
table. The cap therefore holds even with many calls in flight at once.
"""

from __future__ import annotations

import fnmatch
import json
import threading
from dataclasses import dataclass
from pathlib import Path

DEFAULT_PRICES = Path(__file__).resolve().parents[2] / "crack_prices.json"


@dataclass(frozen=True)
class Price:
    input_per_mtok: float
    output_per_mtok: float

    def cost(self, prompt_tokens: int, completion_tokens: int) -> float:
        return (prompt_tokens * self.input_per_mtok + completion_tokens * self.output_per_mtok) / 1_000_000


class PriceTable:
    """Model name -> price. Keys may be exact names or glob patterns such as `gemini-*-flash*`."""

    def __init__(self, prices: dict[str, Price], fallback: Price):
        self.prices = prices
        self.fallback = fallback

    @classmethod
    def load(cls, path: str | Path | None = None, fallback: Price | None = None) -> "PriceTable":
        raw = json.loads(Path(path or DEFAULT_PRICES).read_text())
        models = raw.get("models", raw)
        prices = {
            name: Price(float(p["input_per_mtok"]), float(p["output_per_mtok"]))
            for name, p in models.items()
            if isinstance(p, dict) and "input_per_mtok" in p
        }
        fb = raw.get("fallback") or {"input_per_mtok": 5.0, "output_per_mtok": 15.0}
        return cls(prices, fallback or Price(float(fb["input_per_mtok"]), float(fb["output_per_mtok"])))

    def lookup(self, model: str) -> tuple[Price, bool]:
        """(price, known). Unknown models get the deliberately expensive fallback price."""
        name = model.lower()
        if name in self.prices:
            return self.prices[name], True
        for pattern in sorted(self.prices, key=len, reverse=True):
            if fnmatch.fnmatchcase(name, pattern.lower()):
                return self.prices[pattern], True
        return self.fallback, False


class BudgetExceeded(RuntimeError):
    pass


class Budget:
    def __init__(self, cap_usd: float):
        if cap_usd <= 0:
            raise ValueError("The budget cap must be above zero")
        self.cap = float(cap_usd)
        self.spent = 0.0
        self.reserved = 0.0
        self.calls = 0
        self._lock = threading.Lock()

    def reserve(self, estimate: float) -> float:
        with self._lock:
            if self.spent + self.reserved + estimate > self.cap:
                raise BudgetExceeded(
                    f"Next call (up to ${estimate:.4f}) would pass the ${self.cap:.2f} cap "
                    f"(spent ${self.spent:.4f}, in flight ${self.reserved:.4f})"
                )
            self.reserved += estimate
            return estimate

    def settle(self, reservation: float, actual: float) -> None:
        with self._lock:
            self.reserved = max(0.0, self.reserved - reservation)
            self.spent += max(0.0, actual)
            self.calls += 1

    def release(self, reservation: float) -> None:
        """A call that failed before it was billed."""
        with self._lock:
            self.reserved = max(0.0, self.reserved - reservation)

    @property
    def remaining(self) -> float:
        with self._lock:
            return max(0.0, self.cap - self.spent - self.reserved)


def estimate_tokens(text: str) -> int:
    """Rough token count for budgeting: about four characters per token, rounded up."""
    return max(1, (len(text) + 3) // 4)
