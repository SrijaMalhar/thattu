import { test } from "node:test";
import assert from "node:assert/strict";
import { buildNoticeMessages, extractFacts, missingFacts, refineNotice } from "../notice.js";

const NOTICE = [
  "To: [Promoter / builder name]",
  "Project: Green Acres, RERA registration PRM/KA/RERA/1251/309",
  "Flat: B-404",
  "Date: 2026-12-19",
  "",
  "Subject: Notice of defects under Section 14(3)",
  "",
  "I took possession of the above flat on 2026-11-30. An inspection recorded the following defects:",
  "",
  "1. Hollow-sounding tile: Tile B3, Bathroom (hollow probability 92%).",
  "2. Crack: Wall by window, Hall (1.4 mm at its widest, slight).",
  "",
  "Sealed under evidence head 9f2c1ab4de77c0315b6a8e4401dd2f90.",
  "Rectify free of charge within 30 days, that is by 2027-01-18.",
].join("\n");

test("extractFacts pulls every date and the evidence head", () => {
  const f = extractFacts(NOTICE);
  assert.deepEqual(f.dates, ["2026-12-19", "2026-11-30", "2027-01-18"]);
  assert.equal(f.evidenceHead, "9f2c1ab4de77c0315b6a8e4401dd2f90");
});

test("missingFacts flags a dropped date or head, and is empty when all survive", () => {
  assert.deepEqual(missingFacts(NOTICE, NOTICE), []);
  const dropped = NOTICE.replace("2027-01-18", "some date soon").replace("9f2c1ab4de77c0315b6a8e4401dd2f90", "the sealed hash");
  assert.deepEqual(missingFacts(NOTICE, dropped), ["2027-01-18", "9f2c1ab4de77c0315b6a8e4401dd2f90"]);
});

test("buildNoticeMessages carries the notice, the target language and the no-re-fact rule", () => {
  const msgs = buildNoticeMessages({ noticeText: NOTICE, language: "hi" });
  assert.equal(msgs[0].role, "system");
  assert.match(msgs[0].content, /Hindi/);
  assert.match(msgs[0].content, /Section 14\(3\)/);
  assert.match(msgs[0].content, /do not change, drop or add any date/i);
  assert.match(msgs[1].content, /evidence head 9f2c1ab4de77c0315b6a8e4401dd2f90/);
});

test("refineNotice posts an OpenAI-compatible request and reports no missing facts when all survive", async () => {
  let seen;
  const fakeFetch = async (url, opts) => {
    seen = { url, opts };
    return { ok: true, json: async () => ({ choices: [{ message: { content: `  ${NOTICE}  ` } }] }) };
  };
  const out = await refineNotice({
    baseUrl: "https://gateway.example/v1/", apiKey: "k", model: "gemini-x", noticeText: NOTICE, language: "en", fetchImpl: fakeFetch,
  });
  assert.deepEqual(out.missing, []);
  assert.match(out.text, /Section 14\(3\)/);
  assert.equal(seen.url, "https://gateway.example/v1/chat/completions");
  assert.match(seen.opts.headers.Authorization, /^Bearer k$/);
  assert.equal(JSON.parse(seen.opts.body).model, "gemini-x");
});

test("refineNotice flags a fact the model dropped", async () => {
  const mangled = NOTICE.replace("2027-01-18", "the end of next month");
  const fakeFetch = async () => ({ ok: true, json: async () => ({ choices: [{ message: { content: mangled } }] }) });
  const out = await refineNotice({
    baseUrl: "https://g/v1", apiKey: "k", model: "m", noticeText: NOTICE, fetchImpl: fakeFetch,
  });
  assert.deepEqual(out.missing, ["2027-01-18"]);
});

test("refineNotice refuses without a key", async () => {
  await assert.rejects(() => refineNotice({ baseUrl: "https://g/v1", model: "m", noticeText: NOTICE }), /API key/);
});
