// Polish and translate the RERA Section 14(3) notice through the reskill-console gateway.
//
// The notice is already drafted by rules (see core rera/Letters.kt and its parity in the app). A legal
// letter must read well, so this hands the rule-drafted text to the gateway to tighten the wording and
// to put it in the language the builder actually reads. A legal letter must also stay true: the model
// may reword, never re-fact. So every date and the evidence head are pulled from the original and
// checked against the model's output, and anything the model dropped or changed is flagged to the user,
// who keeps the rule-drafted original as the source of truth.

import { callGateway, LANGUAGES } from "./assistant.js";

/** The dates (YYYY-MM-DD) and the evidence head a notice must carry through unchanged. Pure. */
export function extractFacts(noticeText) {
  const text = String(noticeText || "");
  const dates = [...new Set(text.match(/\d{4}-\d{2}-\d{2}/g) || [])];
  const headMatch = text.match(/\b[0-9a-f]{16,}\b/i);
  return { dates, evidenceHead: headMatch ? headMatch[0] : null };
}

/** Facts from the original that the refined text no longer contains. Pure, so the guard is testable. */
export function missingFacts(original, refined) {
  const facts = extractFacts(original);
  const out = String(refined || "");
  const missing = facts.dates.filter((d) => !out.includes(d));
  if (facts.evidenceHead && !out.includes(facts.evidenceHead)) missing.push(facts.evidenceHead);
  return missing;
}

/** The chat messages that ask the model to reword, not re-fact, the notice. Pure. */
export function buildNoticeMessages({ noticeText, language = "en" }) {
  const lang = LANGUAGES[language] || "English";
  const system =
    `You are a careful legal-drafting assistant helping an Indian flat owner send a defect notice ` +
    `under RERA Section 14(3). Rewrite the notice below in ${lang} so it reads as a clear, formal letter to the builder. ` +
    `Keep every fact exactly as given: do not change, drop or add any date, flat or project number, name, ` +
    `defect, measurement, or the evidence head hash. Do not invent defects, deadlines or legal claims. ` +
    `Keep it concise. Output only the rewritten notice, with no preface or commentary.`;
  const user = `Notice to rewrite in ${lang}:\n\n${String(noticeText || "").trim()}`;
  return [
    { role: "system", content: system },
    { role: "user", content: user },
  ];
}

/**
 * Reword and translate the notice. Returns { text, missing }: the rewritten notice and the list of
 * facts (dates, evidence head) that the model failed to carry through. A non-empty `missing` means
 * keep the original; the UI shows it as a warning.
 */
export async function refineNotice({ baseUrl, apiKey, model, noticeText, language = "en", maxTokens = 600, fetchImpl }) {
  const text = await callGateway({
    baseUrl, apiKey, model, messages: buildNoticeMessages({ noticeText, language }), maxTokens, temperature: 0.2, fetchImpl,
  });
  return { text, missing: missingFacts(noticeText, text) };
}
