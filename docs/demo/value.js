// The cost of a bad handover, in rupees. Pure functions so the page and the tests agree.
//
// Anchors, with sources:
//   - Professional snagging costs about Rs 8,000 to Rs 18,000 for a 1,000 to 2,000 sq ft flat
//     (snagmash360.in home inspection cost guide).
//   - A new flat handed over as "ready" can carry 100 or more defects (nemmadi.in snagging guide).
// Repair cost per sq ft is an assumption the user sets; it is labelled as illustrative in the page.

export const THATTU_PRICE = 499;

/** What a human snagging service would charge for a flat of this size, rounded to Rs 500. */
export function snaggingCost(sqft) {
  const raw = Math.max(6000, sqft * 8); // ~Rs 8/sq ft, with a minimum call-out fee
  return Math.round(raw / 500) * 500;
}

export function estimate({ sqft, repairPerSqft = 50 }) {
  const size = Math.max(100, Math.round(sqft || 0));
  const snag = snaggingCost(size);
  return {
    sqft: size,
    snag,
    thattu: THATTU_PRICE,
    saved: snag - THATTU_PRICE,
    savedMultiple: Math.round(snag / THATTU_PRICE),
    checkpoints: Math.round(size / 25), // ~1 measured checkpoint per 25 sq ft
    repairBill: Math.round((size * repairPerSqft) / 100) * 100,
  };
}

export const rupees = (n) => "Rs " + Math.round(n).toLocaleString("en-IN");
