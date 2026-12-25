// Thattu's business model as pure functions, so the business page and its tests agree.
//
// Sourced anchors (each one is linked on docs/business.html):
//   - Top-7-city housing sales: 1,00,220 units in Q3 2026, Bengaluru 16,670 (Anarock, via Business Today, 29 Sep 2026).
//   - Top-7-city housing sales: 3,95,625 units in calendar 2025 (Anarock).
//   - Karnataka RERA: 2,338 recovery orders since 2017, only 291 buyers (12.45%) got relief (Deccan Herald, 14 Feb 2026).
//   - India building inspection services: USD 1.11 bn (2025) to USD 1.68 bn (2031), 7.01% CAGR (TechSci Research).
//   - Human snagging: about Rs 8,000 to Rs 18,000 a flat (snagmash360 cost guide).
// Prices below are hypotheses to test with buyers, not validated numbers. The page says so.

export const SOURCED = Object.freeze({
  top7SalesQ3_2026: 100220,
  bengaluruSalesQ3_2026: 16670,
  top7Sales2025: 395625,
  kreraRecoveryOrders: 2338,
  kreraBuyersRelieved: 291,
  inspectionMarketUsdBn2025: 1.11,
  inspectionMarketUsdBn2031: 1.68,
  inspectionMarketCagr: 0.0701,
  humanSnagLow: 8000,
  humanSnagHigh: 18000,
});

export const GST = 0.18; // GST on digital services in India, included in the sticker price
export const STORE_FEE = 0.15; // Google Play service fee on the first USD 1M of yearly revenue

/** Who pays, what for, and the price we will test. `unit` is what one sale buys. */
export const SEGMENTS = Object.freeze([
  { id: "buyer", who: "Homebuyer at handover", buys: "One sealed self-inspection report for a flat", price: 499, unit: "report", channel: "Play Store, builder handover kits, home-loan lenders" },
  { id: "tenant", who: "Tenant at move-in and move-out", buys: "A sealed condition report pair that settles the deposit", price: 199, unit: "tenancy", channel: "Rental platforms, PG and co-living operators" },
  { id: "society", who: "Housing society (RWA)", buys: "Yearly licence: every flat, common areas, the repeat-defect dashboard", price: 4999, unit: "society / year", channel: "Society-management apps, federation meetups" },
  { id: "builder", who: "Builder QA team", buys: "Pre-handover inspection per unit, CSV snag export", price: 99, unit: "unit", channel: "Direct sales to mid-size Bengaluru builders" },
  { id: "lender", who: "Home-loan lender or insurer", buys: "A verified snag-free handover certificate before final disbursal", price: 299, unit: "certificate", channel: "Partnership; buyer gets it free, lender pays" },
]);

/** What Thattu keeps from one sale after GST (inclusive) and the store fee. Rounded to the rupee. */
export function netPerSale(price, { storeFee = STORE_FEE } = {}) {
  const exGst = price / (1 + GST);
  return Math.round(exGst * (1 - storeFee));
}

/**
 * Marginal cost of one more report. Everything runs on the buyer's phone and the verifier is a static
 * web page, so there is no server inference and no per-report storage. The only per-sale costs are tax
 * and the store fee, which `netPerSale` already takes out. We still carry a small support allowance.
 */
export function marginalCost({ supportPerSale = 10 } = {}) {
  return { inference: 0, storage: 0, verification: 0, support: supportPerSale, total: supportPerSale };
}

/** Contribution margin per sale as a share of the sticker price. */
export function contributionMargin(price, opts = {}) {
  const net = netPerSale(price, opts) - marginalCost(opts).total;
  return { net, share: net / price };
}

/** Yearly revenue if `attachRate` of new homes in the top 7 cities buy one report at `price`. */
export function buyerWedge({ homesPerYear = SOURCED.top7Sales2025, attachRate = 0.01, price = 499 } = {}) {
  const rate = Math.min(1, Math.max(0, attachRate));
  const reports = Math.round(homesPerYear * rate);
  return { reports, gross: reports * price, net: reports * netPerSale(price) };
}

/** What a buyer saves against human snagging at the low and high ends of the published band. */
export function buyerSaving(price = 499) {
  return { low: SOURCED.humanSnagLow - price, high: SOURCED.humanSnagHigh - price, cheaperBy: Math.round(SOURCED.humanSnagLow / price) };
}

/** Share of K-RERA recovery orders that turned into relief: the reason to fix before RERA, not after. */
export function reraReliefShare() {
  return SOURCED.kreraBuyersRelieved / SOURCED.kreraRecoveryOrders;
}

export const rupees = (n) => "Rs " + Math.round(n).toLocaleString("en-IN");
/** Big rupee amounts the Indian way: lakh below a crore, crore above. */
export const crore = (n) =>
  n >= 1e7
    ? "Rs " + (n / 1e7).toLocaleString("en-IN", { maximumFractionDigits: 2 }) + " crore"
    : "Rs " + (n / 1e5).toLocaleString("en-IN", { maximumFractionDigits: 1 }) + " lakh";
