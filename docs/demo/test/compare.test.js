import { test } from "node:test";
import assert from "node:assert/strict";
import { explainAcross } from "../assistant.js";

const records = [
  { room: "Bathroom", location: "Tile B3", kind: "TAP", measurement: { value: 0.92, unit: "p_hollow" }, defect_confidence: 0.9 },
];

// A fake gateway that answers with the model name, but refuses one chosen model.
const fakeGateway = (failModel) => async (url, opts) => {
  const model = JSON.parse(opts.body).model;
  if (model === failModel) return { ok: false, status: 429, text: async () => "rate limited" };
  return { ok: true, json: async () => ({ choices: [{ message: { content: `answer from ${model}` } }] }) };
};

test("explainAcross returns one result per model, in order", async () => {
  const out = await explainAcross({
    baseUrl: "https://g/v1", apiKey: "k", models: ["gemini-x", "claude-y"], records, fetchImpl: fakeGateway(),
  });
  assert.equal(out.length, 2);
  assert.deepEqual(out.map((r) => r.model), ["gemini-x", "claude-y"]);
  assert.equal(out[0].text, "answer from gemini-x");
  assert.equal(out[1].text, "answer from claude-y");
});

test("one model failing does not sink the others", async () => {
  const out = await explainAcross({
    baseUrl: "https://g/v1", apiKey: "k", models: ["gemini-x", "claude-y"], records, fetchImpl: fakeGateway("gemini-x"),
  });
  assert.match(out[0].error, /429/);
  assert.equal(out[0].text, undefined);
  assert.equal(out[1].text, "answer from claude-y");
});

test("blank and duplicate-whitespace model entries are dropped", async () => {
  const out = await explainAcross({
    baseUrl: "https://g/v1", apiKey: "k", models: ["  gemini-x  ", "", "   "], records, fetchImpl: fakeGateway(),
  });
  assert.equal(out.length, 1);
  assert.equal(out[0].model, "gemini-x");
});

test("explainAcross refuses when no model is given", async () => {
  await assert.rejects(() => explainAcross({ baseUrl: "https://g/v1", apiKey: "k", models: [" ", ""], records }), /at least one model/);
});
