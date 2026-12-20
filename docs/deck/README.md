# Thattu pitch deck

Ten slides for the iQOO Builders Cup 2026 Round 2 portal.

- **PDF:** [`thattu-deck.pdf`](thattu-deck.pdf) (10 pages, 16:9, fonts embedded)
- **Web:** [srijamalhar.github.io/thattu/deck/](https://srijamalhar.github.io/thattu/deck/) (same file as the source, prints to the same PDF)

| # | Slide | Lead number |
|---|---|---|
| 1 | The problem | 291 of 2,338 K-RERA recovery orders became relief |
| 2 | The moment: handover day | 30 days to fix, under RERA Section 14(3) |
| 3 | The live demo | 2 of 2 hollow tiles found on the blind board |
| 4 | How it works on the phone | 5 phone parts, 5 instruments, 0 bytes uploaded |
| 5 | Measured results | 3,000 of 3,000 forgeries caught, 280 tests |
| 6 | Who pays and how much | ₹499 per flat report |
| 7 | Market size | USD 1.11B (2025) to 1.68B (2031) |
| 8 | Competition | 326 entries, one working hollow-tile tester |
| 9 | Finale plan on the iQOO 16 | Gemma 4 E2B on the Hexagon NPU |
| 10 | The team | Srija Malhar and Sriya Malhar |

Every price matches [`docs/business.html`](../business.html) and every test figure matches the README.
Prices are marked as hypotheses on the slide, and tap accuracy is marked as measured on synthetic taps.

## Rebuild

```sh
# from the repository root; needs Playwright with Chromium, and network for the web fonts
node docs/deck/build.mjs          # writes docs/deck/thattu-deck.pdf
node docs/deck/build.mjs --png    # also writes docs/deck/preview/slide-NN.png
```

The phone screenshots in [`shots/`](shots) are the live web demo at a 400 px wide mobile viewport.
