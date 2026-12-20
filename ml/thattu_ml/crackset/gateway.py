"""A small OpenAI-compatible client for the reskill-console gateway.

Only the standard library is used, and the HTTP transport is injectable so tests never need a key or
a network. The API key is held in memory only: it is never logged, never written to disk, and scrubbed
from any error text the gateway sends back.
"""

from __future__ import annotations

import json
import time
import urllib.error
import urllib.request
from dataclasses import dataclass, field
from typing import Callable, Mapping

# (method, url, headers, body, timeout) -> (status, headers, body)
Transport = Callable[[str, str, Mapping[str, str], bytes | None, float], tuple[int, Mapping[str, str], bytes]]

RETRY_STATUSES = {408, 409, 425, 429, 500, 502, 503, 504}


class GatewayError(RuntimeError):
    """A gateway call that failed for good. `status` is the HTTP status, or 0 for a network error."""

    def __init__(self, message: str, status: int = 0):
        super().__init__(message)
        self.status = status


@dataclass
class Completion:
    text: str
    model: str
    prompt_tokens: int
    completion_tokens: int
    reported_cost_usd: float | None
    latency_s: float
    raw_usage: dict = field(default_factory=dict)


def urllib_transport(method, url, headers, body, timeout):
    req = urllib.request.Request(url, data=body, method=method, headers=dict(headers))
    try:
        with urllib.request.urlopen(req, timeout=timeout) as res:
            return res.status, dict(res.headers.items()), res.read()
    except urllib.error.HTTPError as e:
        return e.code, dict(e.headers.items()) if e.headers else {}, e.read() or b""


def reported_cost(usage: Mapping, headers: Mapping[str, str]) -> float | None:
    """The cost the gateway itself reports, when it reports one.

    OpenRouter-style gateways put it in `usage.cost`, LiteLLM-style ones in an
    `x-litellm-response-cost` header. A reported cost always wins over our own price table.
    """
    for key in ("cost", "total_cost", "cost_usd"):
        value = usage.get(key) if usage else None
        if isinstance(value, (int, float)) and value >= 0:
            return float(value)
    lowered = {k.lower(): v for k, v in (headers or {}).items()}
    for key in ("x-litellm-response-cost", "x-request-cost", "x-cost-usd"):
        if key in lowered:
            try:
                value = float(lowered[key])
            except (TypeError, ValueError):
                continue
            if value >= 0:
                return value
    return None


class Gateway:
    def __init__(
        self,
        base_url: str,
        api_key: str,
        transport: Transport | None = None,
        timeout: float = 90.0,
        retries: int = 4,
        sleep: Callable[[float], None] = time.sleep,
        clock: Callable[[], float] = time.monotonic,
    ):
        if not base_url:
            raise GatewayError("RESKILL_BASE_URL is not set")
        if not api_key:
            raise GatewayError("RESKILL_API_KEY is not set")
        self.base_url = base_url.rstrip("/")
        self._key = api_key
        self._transport = transport or urllib_transport
        self.timeout = timeout
        self.retries = retries
        self._sleep = sleep
        self._clock = clock

    def __repr__(self) -> str:  # never show the key, even in a traceback
        return f"Gateway(base_url={self.base_url!r}, api_key=***)"

    def scrub(self, text: str) -> str:
        return text.replace(self._key, "***") if self._key else text

    def _request(self, method: str, path: str, payload: dict | None) -> tuple[dict, Mapping[str, str]]:
        url = self.base_url + path
        headers = {"Authorization": f"Bearer {self._key}", "Accept": "application/json"}
        body = None
        if payload is not None:
            headers["Content-Type"] = "application/json"
            body = json.dumps(payload).encode()
        last = ""
        status = 0
        for attempt in range(self.retries + 1):
            try:
                status, res_headers, res_body = self._transport(method, url, headers, body, self.timeout)
            except (urllib.error.URLError, TimeoutError, ConnectionError, OSError) as e:
                status, last = 0, f"network error: {e}"
            else:
                if 200 <= status < 300:
                    try:
                        return json.loads(res_body or b"{}"), res_headers
                    except json.JSONDecodeError:
                        raise GatewayError("The gateway returned something that is not JSON", status)
                last = res_body.decode("utf-8", "replace")[:300]
                if status not in RETRY_STATUSES:
                    break
            if attempt < self.retries:
                self._sleep(min(30.0, 1.5 * 2**attempt))
        raise GatewayError(self.scrub(f"Gateway returned {status or 'no response'}: {last}"), status)

    def list_models(self) -> list[str]:
        data, _ = self._request("GET", "/models", None)
        items = data.get("data", data.get("models", []))
        ids = [m.get("id") if isinstance(m, dict) else str(m) for m in items]
        return sorted(i for i in ids if i)

    def chat(self, model: str, messages: list, max_tokens: int = 300, temperature: float = 0.0,
             json_mode: bool = False) -> Completion:
        payload = {"model": model, "messages": messages, "max_tokens": max_tokens, "temperature": temperature}
        if json_mode:
            payload["response_format"] = {"type": "json_object"}
        start = self._clock()
        data, headers = self._request("POST", "/chat/completions", payload)
        latency = self._clock() - start
        try:
            content = data["choices"][0]["message"]["content"]
        except (KeyError, IndexError, TypeError):
            raise GatewayError("The gateway returned no message")
        if isinstance(content, list):  # some providers return content parts
            content = "".join(p.get("text", "") for p in content if isinstance(p, dict))
        usage = data.get("usage") or {}
        return Completion(
            text=(content or "").strip(),
            model=data.get("model") or model,
            prompt_tokens=int(usage.get("prompt_tokens") or usage.get("input_tokens") or 0),
            completion_tokens=int(usage.get("completion_tokens") or usage.get("output_tokens") or 0),
            reported_cost_usd=reported_cost(usage, headers),
            latency_s=round(latency, 3),
            raw_usage={k: v for k, v in usage.items() if isinstance(v, (int, float))},
        )
