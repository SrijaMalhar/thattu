// Renders crack-card.svg at several camera resolutions and measures every crack with the
// web demo's pipeline (the same arithmetic as the app), as a check that the card and the
// measurement agree before printing it for a demo.
//
//   npm i -g playwright   (or any install that `require("playwright")` can find)
//   node docs/kit/check-card.mjs 3 5 10
import { createRequire } from "node:module";
import fs from "node:fs";
import { fileURLToPath } from "node:url";
import { segmentCrack, measureCrack } from "../demo/vision.js";

const { chromium } = createRequire(import.meta.url)("playwright");
const here = fileURLToPath(new URL(".", import.meta.url));
const svg = fs.readFileSync(`${here}/crack-card.svg`, "utf8");
const WIDTHS_MM = [0.5, 1.5, 3, 6, 12];
const ROW_TOP_MM = 52;
const ROW_STEP_MM = 44;

const browser = await chromium.launch();
for (const pxPerMm of (process.argv.slice(2).length ? process.argv.slice(2) : ["3", "5", "10"]).map(Number)) {
  const page = await browser.newPage();
  await page.setContent(`<body style="margin:0">${svg}</body>`);
  console.log(`\n${pxPerMm} px per mm`);
  for (let i = 0; i < WIDTHS_MM.length; i++) {
    const top = ROW_TOP_MM + i * ROW_STEP_MM;
    const crop = { x: 30, y: top + 6, w: 170, h: 34 }; // mm: the crack and its targets, no text
    const gray = await page.evaluate(async ({ crop, pxPerMm }) => {
      const el = document.querySelector("svg");
      const img = new Image();
      img.src = "data:image/svg+xml;base64," + btoa(unescape(encodeURIComponent(new XMLSerializer().serializeToString(el))));
      await img.decode();
      const c = document.createElement("canvas");
      c.width = Math.round(210 * pxPerMm);
      c.height = Math.round(297 * pxPerMm);
      const g = c.getContext("2d");
      g.drawImage(img, 0, 0, c.width, c.height);
      const [x, y, w, h] = [crop.x, crop.y, crop.w, crop.h].map((v) => Math.round(v * pxPerMm));
      const d = g.getImageData(x, y, w, h).data;
      const out = new Array(w * h);
      for (let k = 0; k < w * h; k++) out[k] = 0.299 * d[4 * k] + 0.587 * d[4 * k + 1] + 0.114 * d[4 * k + 2];
      return { w, h, out };
    }, { crop, pxPerMm });
    // Paper photographs grey, not white, and the sensor adds noise.
    let seed = 7 + i;
    const rnd = () => (seed = (seed * 16807) % 2147483647) / 2147483647;
    const pixels = Uint8Array.from(gray.out, (v) => Math.max(0, Math.min(255, Math.round(40 + (v * 190) / 255 + (rnd() + rnd() + rnd() - 1.5) * 6))));
    const bits = segmentCrack({ width: gray.w, height: gray.h, pixels });
    if (!bits) {
      console.log(`  ${WIDTHS_MM[i]} mm: no crack found`);
      continue;
    }
    const m = measureCrack(bits, gray.w, gray.h, 1 / pxPerMm);
    console.log(`  ${WIDTHS_MM[i]} mm: reads ${m.maxWidthMm.toFixed(2)} mm, ${m.category.label}, confidence ${m.measurementConfidence.toFixed(2)}`);
  }
  await page.close();
}
await browser.close();
