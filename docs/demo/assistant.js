// Tikki explains a signed report in plain language, through the reskill-console gateway.
//
// reskill-console is the hackathon's AI gateway: one key, many models (Gemini, Claude and others),
// OpenAI-compatible. We send only the already-public report summary, never the private key, the
// seal or raw media, so a cloud explanation costs nothing in privacy. On the phone the on-device
// agent is the offline path; this is the richer, online one, and it is what spends the credits.

const LANGUAGES = { en: "English", hi: "Hindi", kn: "Kannada" };

/** Human-readable findings from the report's records. Pure, so the prompt is testable. */
export function summariseFindings(records) {
  return (records || []).map((r) => {
    const m = r.measurement;
    let reading;
    switch (r.kind) {
      case "TAP":
        reading = m ? `hollow-tile probability ${(m.value * 100).toFixed(0)}%` : "tap test";
        break;
      case "SLOPE":
      case "DRAIN":
        reading = m ? `floor falls ${m.value.toFixed(2)} ${m.unit} (negative means away from the drain)` : "slope check";
        break;
      case "CRACK":
        reading = m ? `crack ${m.value.toFixed(2)} ${m.unit} wide` : "crack check";
        break;
      case "PONDING":
        reading = "water pooled instead of draining";
        break;
      case "DAMP":
        reading = "damp or seepage";
        break;
      default:
        reading = m ? `${m.value} ${m.unit}` : r.kind.toLowerCase();
    }
    const where = `${r.room}, ${String(r.location).replace(/\s+/g, " ").trim()}`;
    return `${where}: ${reading} (defect confidence ${(r.defect_confidence ?? r.defectConfidence ?? 0).toFixed(2)})`;
  });
}

/** The chat messages sent to the model. Pure. */
export function buildMessages({ records, language = "en" }) {
  const lang = LANGUAGES[language] || "English";
  const findings = summariseFindings(records);
  const system =
    `You are Tikki, a friendly home-inspection assistant for Indian homebuyers. ` +
    `Explain a signed inspection report to a flat owner in ${lang}, in plain, warm language, in under 140 words. ` +
    `Say which findings matter most and, where a defect is real, remind them that RERA Section 14(3) lets them ask the builder to fix it free within 30 days. ` +
    `Use only the findings given; never invent a defect. End with one concrete next step.`;
  const user =
    `Here are the signed findings from the inspection:\n` +
    (findings.length ? findings.map((f, i) => `${i + 1}. ${f}`).join("\n") : "No findings recorded.") +
    `\n\nWrite the explanation now, in ${lang}.`;
  return [
    { role: "system", content: system },
    { role: "user", content: user },
  ];
}

/**
 * The shared reskill-console call. OpenAI-compatible: POST {baseUrl}/chat/completions with a Bearer
 * key. `model` is whatever reskill-console exposes (e.g. a Gemini or a Claude model name). fetchImpl
 * is injectable so callers can be tested without a network.
 */
export async function callGateway({ baseUrl, apiKey, model, messages, maxTokens = 400, temperature = 0.4, fetchImpl }) {
  if (!baseUrl) throw new Error("Set the reskill-console base URL");
  if (!apiKey) throw new Error("Set your reskill-console API key");
  if (!model) throw new Error("Choose a model");
  const doFetch = fetchImpl || globalThis.fetch;
  const url = baseUrl.replace(/\/+$/, "") + "/chat/completions";
  const res = await doFetch(url, {
    method: "POST",
    headers: { "Content-Type": "application/json", Authorization: `Bearer ${apiKey}` },
    body: JSON.stringify({ model, messages, max_tokens: maxTokens, temperature }),
  });
  if (!res.ok) throw new Error(`Gateway returned ${res.status}: ${(await res.text()).slice(0, 200)}`);
  const data = await res.json();
  const text = data?.choices?.[0]?.message?.content;
  if (!text) throw new Error("The gateway returned no text");
  return text.trim();
}

/**
 * Ask the gateway to explain the report. fetchImpl is injectable so the message building can be
 * tested without a network.
 */
export async function explainReport({ baseUrl, apiKey, model, records, language = "en", maxTokens = 400, fetchImpl }) {
  return callGateway({ baseUrl, apiKey, model, messages: buildMessages({ records, language }), maxTokens, temperature: 0.4, fetchImpl });
}

export { LANGUAGES };

/**
 * Explain the same report with several models at once, for a side-by-side view. Each model is called
 * independently, so one model failing yields an { error } for that column instead of sinking the
 * rest. Results keep the order the models were given. This is the view that spends credits across
 * platforms: ask Gemini and Claude the same question and compare the answers.
 */
export async function explainAcross({ baseUrl, apiKey, models, records, language = "en", maxTokens = 400, fetchImpl }) {
  const list = (models || []).map((m) => String(m).trim()).filter(Boolean);
  if (list.length === 0) throw new Error("Choose at least one model");
  return Promise.all(
    list.map(async (model) => {
      try {
        const text = await explainReport({ baseUrl, apiKey, model, records, language, maxTokens, fetchImpl });
        return { model, text };
      } catch (e) {
        return { model, error: String(e.message || e) };
      }
    }),
  );
}
