// RERA Section 14(3) clock, matching core/.../rera/ReraClock.kt.
// Dates are ISO strings (YYYY-MM-DD) and all maths is done in UTC days.

export const LIABILITY_YEARS = 5;
export const REPAIR_DAYS = 30;

const parse = (d) => {
  const [y, m, day] = d.split("-").map(Number);
  return Date.UTC(y, m - 1, day);
};
const iso = (ms) => new Date(ms).toISOString().slice(0, 10);
const DAY = 86400000;

export function liabilityEndsOn(possession) {
  const [y, m, d] = possession.split("-").map(Number);
  const end = new Date(Date.UTC(y + LIABILITY_YEARS, m - 1, d));
  if (end.getUTCMonth() !== m - 1) end.setUTCDate(0); // 29 Feb -> 28 Feb, as java.time does
  return iso(end.getTime());
}

export const isWithinLiability = (possession, reportedOn) =>
  parse(reportedOn) >= parse(possession) && parse(reportedOn) <= parse(liabilityEndsOn(possession));

export const repairDueOn = (served) => iso(parse(served) + REPAIR_DAYS * DAY);

export const daysLeft = (claim, today) => Math.round((parse(repairDueOn(claim.noticeServedOn)) - parse(today)) / DAY);

/** OUTSIDE_LIABILITY, AWAITING_REPAIR, RESCAN_DUE, FIXED or ESCALATE. */
export function stage(claim, today) {
  const due = parse(repairDueOn(claim.noticeServedOn));
  if (!isWithinLiability(claim.possessionOn, claim.noticeServedOn)) return "OUTSIDE_LIABILITY";
  if (claim.rescan === "FIXED") return "FIXED";
  if (parse(today) < due) return "AWAITING_REPAIR";
  if (claim.rescan === "NOT_FIXED" && claim.rescanOn && parse(claim.rescanOn) >= due) return "ESCALATE";
  return "RESCAN_DUE";
}
