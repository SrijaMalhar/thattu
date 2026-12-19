import { test } from "node:test";
import assert from "node:assert/strict";
import { THATTU_PRICE, estimate, rupees, snaggingCost } from "../value.js";

test("snagging cost lands in the Rs 8,000 to 18,000 band for a standard flat", () => {
  assert.ok(snaggingCost(1000) >= 8000 && snaggingCost(1000) <= 18000, snaggingCost(1000));
  assert.ok(snaggingCost(2000) >= 8000 && snaggingCost(2000) <= 18000, snaggingCost(2000));
});

test("a small flat still pays the minimum call-out fee", () => {
  assert.equal(snaggingCost(200), 6000);
});

test("estimate reports the saving against Thattu", () => {
  const e = estimate({ sqft: 1200, repairPerSqft: 50 });
  assert.equal(e.thattu, THATTU_PRICE);
  assert.equal(e.saved, e.snag - THATTU_PRICE);
  assert.ok(e.savedMultiple >= 10, "Thattu should undercut human snagging at least 10x");
  assert.equal(e.repairBill, 60000);
  assert.ok(e.checkpoints > 0);
});

test("rupees formats in the Indian system", () => {
  assert.equal(rupees(1234567), "Rs 12,34,567");
});
