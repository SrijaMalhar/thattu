import { test } from "node:test";
import assert from "node:assert/strict";
import { daysLeft, isWithinLiability, repairDueOn, stage } from "../rera.js";

const claim = { possessionOn: "2025-03-01", noticeServedOn: "2026-12-20" };

test("same deadlines as the kotlin clock", () => {
  assert.equal(repairDueOn("2026-12-20"), "2027-01-19");
  assert.equal(daysLeft(claim, "2026-12-20"), 30);
  assert.ok(isWithinLiability("2025-03-01", "2030-03-01"));
  assert.ok(!isWithinLiability("2025-03-01", "2030-03-02"));
});

test("stages follow the clock", () => {
  assert.equal(stage(claim, "2027-01-05"), "AWAITING_REPAIR");
  assert.equal(stage(claim, "2027-01-19"), "RESCAN_DUE");
  assert.equal(stage({ ...claim, rescan: "NOT_FIXED", rescanOn: "2027-01-20" }, "2027-01-20"), "ESCALATE");
  assert.equal(stage({ ...claim, rescan: "FIXED", rescanOn: "2027-01-10" }, "2027-02-01"), "FIXED");
  assert.equal(stage({ possessionOn: "2025-03-01", noticeServedOn: "2030-06-01" }, "2030-06-02"), "OUTSIDE_LIABILITY");
});
