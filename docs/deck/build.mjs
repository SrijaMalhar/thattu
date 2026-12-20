// Renders docs/deck/index.html to docs/deck/thattu-deck.pdf (one 1920 x 1080 page per slide)
// and docs/deck/preview/slide-NN.png. Needs Playwright with Chromium and network for the web fonts.
//   node docs/deck/build.mjs
import { createRequire } from "node:module";
import { fileURLToPath, pathToFileURL } from "node:url";
import { dirname, join } from "node:path";
import { mkdirSync } from "node:fs";

const require = createRequire(import.meta.url);
const { chromium } = require("playwright");
const here = dirname(fileURLToPath(import.meta.url));
const url = pathToFileURL(join(here, "index.html")).href;

const browser = await chromium.launch();
const page = await browser.newPage({ viewport: { width: 1920, height: 1080 }, deviceScaleFactor: 1 });
await page.goto(url, { waitUntil: "networkidle" });
await page.evaluate(() => document.fonts.ready);
await page.emulateMedia({ media: "print" });
await page.pdf({ path: join(here, "thattu-deck.pdf"), width: "1920px", height: "1080px", printBackground: true, preferCSSPageSize: true });

if (process.argv.includes("--png")) {
  mkdirSync(join(here, "preview"), { recursive: true });
  const slides = await page.$$(".slide");
  for (let i = 0; i < slides.length; i++) {
    await slides[i].screenshot({ path: join(here, "preview", `slide-${String(i + 1).padStart(2, "0")}.png`) });
  }
}
console.log("Wrote thattu-deck.pdf from", (await page.$$(".slide")).length, "slides");
await browser.close();
