import { test } from "node:test";
import assert from "node:assert/strict";
import { buildMessages, explainReport, summariseFindings } from "../assistant.js";

const records = [
  { room: "Bathroom", location: "Tile B3", kind: "TAP", measurement: { value: 0.92, unit: "p_hollow" }, defect_confidence: 0.9 },
  { room: "Bathroom", location: "floor", kind: "DRAIN", measurement: { value: -3.25, unit: "mm/m" }, defect_confidence: 0.6 },
  { room: "Hall", location: "Wall by window", kind: "CRACK", measurement: { value: 1.44, unit: "mm" }, defect_confidence: 0.5 },
];

test("findings read in plain language", () => {
  const f = summariseFindings(records);
  assert.match(f[0], /hollow-tile probability 92%/);
  assert.match(f[1], /falls -3.25 mm\/m/);
  assert.match(f[2], /crack 1.44 mm wide/);
});

test("messages carry the findings, the language and the RERA hook, and invent nothing", () => {
  const msgs = buildMessages({ records, language: "kn" });
  assert.equal(msgs[0].role, "system");
  assert.match(msgs[0].content, /Kannada/);
  assert.match(msgs[0].content, /RERA Section 14\(3\)/);
  assert.match(msgs[0].content, /never invent/i);
  assert.match(msgs[1].content, /hollow-tile probability 92%/);
});

test("explainReport posts an OpenAI-compatible request and returns the text", async () => {
  let seen;
  const fakeFetch = async (url, opts) => {
    seen = { url, opts };
    return { ok: true, json: async () => ({ choices: [{ message: { content: "  Your bathroom tile sounds hollow.  " } }] }) };
  };
  const out = await explainReport({
    baseUrl: "https://gateway.example/v1/", apiKey: "k", model: "claude-x", records, language: "en", fetchImpl: fakeFetch,
  });
  assert.equal(out, "Your bathroom tile sounds hollow.");
  assert.equal(seen.url, "https://gateway.example/v1/chat/completions");
  assert.match(seen.opts.headers.Authorization, /^Bearer k$/);
  const body = JSON.parse(seen.opts.body);
  assert.equal(body.model, "claude-x");
  assert.equal(body.messages.length, 2);
});

test("explainReport refuses without a key", async () => {
  await assert.rejects(() => explainReport({ baseUrl: "https://g/v1", model: "m", records }), /API key/);
});
