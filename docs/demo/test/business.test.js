import { test } from "node:test";
import assert from "node:assert/strict";
import { SEGMENTS, SOURCED, buyerSaving, buyerWedge, contributionMargin, crore, marginalCost, netPerSale, reraReliefShare } from "../business.js";

test("net per sale strips inclusive GST and the store fee", () => {
  // 499 / 1.18 = 422.88; x 0.85 = 359.45
  assert.equal(netPerSale(499), 359);
  assert.equal(netPerSale(499, { storeFee: 0 }), 423);
});

test("on-device design means no inference, storage or verification cost per report", () => {
  const c = marginalCost();
  assert.equal(c.inference + c.storage + c.verification, 0);
  assert.ok(contributionMargin(499).share > 0.65, "contribution margin should stay above 65%");
});

test("a 1% attach rate on 2025 top-7 sales is about 4,000 reports", () => {
  const w = buyerWedge({ attachRate: 0.01 });
  assert.equal(w.reports, Math.round(SOURCED.top7Sales2025 * 0.01));
  assert.equal(w.gross, w.reports * 499);
  assert.ok(w.net < w.gross);
  assert.equal(buyerWedge({ attachRate: 2 }).reports, SOURCED.top7Sales2025, "attach rate is clamped to 100%");
});

test("the RERA relief share matches the 12.45% Deccan Herald reported", () => {
  assert.equal(Math.round(reraReliefShare() * 10000) / 100, 12.45);
});

test("every segment names who pays, what they buy, a price and a channel", () => {
  assert.ok(SEGMENTS.length >= 4);
  for (const s of SEGMENTS) {
    assert.ok(s.who && s.buys && s.channel && s.unit, s.id);
    assert.ok(Number.isFinite(s.price) && s.price > 0, s.id);
  }
  const s = buyerSaving(499);
  assert.equal(s.low, 7501);
  assert.ok(s.cheaperBy >= 16);
  assert.equal(crore(19_74_12_875), "Rs 19.74 crore");
  assert.equal(crore(19_74_044), "Rs 19.7 lakh");
});
