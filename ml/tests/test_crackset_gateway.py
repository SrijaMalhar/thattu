import json

import pytest

from thattu_ml.crackset.budget import Budget, BudgetExceeded, Price, PriceTable
from thattu_ml.crackset.gateway import Gateway, GatewayError, reported_cost

KEY = "sk-test-SECRET-123"


def fake_transport(responses, seen):
    def transport(method, url, headers, body, timeout):
        seen.append({"method": method, "url": url, "headers": dict(headers), "body": body})
        status, hdrs, payload = responses.pop(0)
        return status, hdrs, payload if isinstance(payload, bytes) else json.dumps(payload).encode()
    return transport


def ok_body(text="{}", usage=None):
    return {"model": "m", "choices": [{"message": {"content": text}}],
            "usage": usage or {"prompt_tokens": 1000, "completion_tokens": 100}}


def test_chat_sends_openai_shape_and_reads_usage():
    seen = []
    gw = Gateway("https://gw.example/v1/", KEY, fake_transport([(200, {}, ok_body("hi"))], seen))
    c = gw.chat("gemini-2.0-flash", [{"role": "user", "content": "x"}], max_tokens=50)
    assert seen[0]["url"] == "https://gw.example/v1/chat/completions"
    assert seen[0]["headers"]["Authorization"] == f"Bearer {KEY}"
    sent = json.loads(seen[0]["body"])
    assert sent["model"] == "gemini-2.0-flash" and sent["max_tokens"] == 50 and sent["temperature"] == 0.0
    assert (c.text, c.prompt_tokens, c.completion_tokens, c.reported_cost_usd) == ("hi", 1000, 100, None)


def test_retries_rate_limits_then_succeeds():
    seen, sleeps = [], []
    responses = [(429, {}, b"slow down"), (503, {}, b"busy"), (200, {}, ok_body("done"))]
    gw = Gateway("https://gw", KEY, fake_transport(responses, seen), sleep=sleeps.append)
    assert gw.chat("m", []).text == "done"
    assert len(seen) == 3 and len(sleeps) == 2


def test_client_errors_fail_fast_and_never_echo_the_key():
    seen = []
    gw = Gateway("https://gw", KEY, fake_transport([(401, {}, f"bad key {KEY}".encode())], seen), sleep=lambda s: None)
    with pytest.raises(GatewayError) as e:
        gw.chat("m", [])
    assert e.value.status == 401 and KEY not in str(e.value) and len(seen) == 1
    assert KEY not in repr(gw)


def test_missing_secrets_are_named():
    with pytest.raises(GatewayError, match="RESKILL_API_KEY"):
        Gateway("https://gw", "")
    with pytest.raises(GatewayError, match="RESKILL_BASE_URL"):
        Gateway("", KEY)


def test_list_models_reads_openai_model_list():
    seen = []
    body = {"data": [{"id": "gemini-2.0-flash"}, {"id": "claude-3-5-sonnet"}]}
    gw = Gateway("https://gw", KEY, fake_transport([(200, {}, body)], seen))
    assert gw.list_models() == ["claude-3-5-sonnet", "gemini-2.0-flash"]
    assert seen[0]["method"] == "GET" and seen[0]["url"].endswith("/models")


def test_reported_cost_prefers_the_gateway():
    assert reported_cost({"cost": 0.0123}, {}) == 0.0123
    assert reported_cost({}, {"X-LiteLLM-Response-Cost": "0.5"}) == 0.5
    assert reported_cost({}, {}) is None


def test_price_table_globs_and_expensive_fallback():
    table = PriceTable.load()
    flash, known = table.lookup("gemini-2.0-flash-001")
    assert known and flash.input_per_mtok == 0.10
    lite, _ = table.lookup("gemini-2.5-flash-lite")
    assert lite.output_per_mtok == 0.40  # the longer, more specific pattern wins
    unknown, known = table.lookup("mystery-model")
    assert not known and unknown.input_per_mtok >= 5.0
    assert Price(1.0, 2.0).cost(1_000_000, 500_000) == pytest.approx(2.0)


def test_budget_cap_counts_in_flight_reservations():
    b = Budget(1.0)
    r1 = b.reserve(0.6)
    with pytest.raises(BudgetExceeded):
        b.reserve(0.6)  # 0.6 already in flight
    b.settle(r1, 0.2)
    b.reserve(0.6)
    assert b.spent == pytest.approx(0.2) and b.remaining == pytest.approx(0.2)
    with pytest.raises(ValueError):
        Budget(0)
