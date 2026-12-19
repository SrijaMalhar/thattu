# Demo kit

Everything the jury touches in the finale demo, with what to build and what Thattu should report.
Print and build these before travelling; the [finale plan](../finale-plan.md) lists the rest of the bag.

## Crack test card

[`crack-card.svg`](crack-card.svg) is an A4 page with five straight cracks of known width and, beside
each, two targets exactly 50 mm apart for the scale.

1. Open the SVG in a browser and print at **100% (actual size)**. Check the green bar with a ruler: it
   must be 100 mm. If it isn't, the printer scaled the page and every reading will be off by the same ratio.
2. In the app, open **Crack width**, frame one crack and its two targets, and capture.
3. Tap the two target centres and enter **50** mm.

| Crack | Width | Thattu should read | BRE Digest 251 category |
|---|---|---|---|
| A | 0.5 mm | 0.5 mm (move closer if confidence is low) | 1, very slight |
| B | 1.5 mm | 1.5 mm | 2, slight |
| C | 3 mm | 3 mm | 2, slight |
| D | 6 mm | 6 mm, flagged for an engineer | 3, moderate |
| E | 12 mm | 12 mm, flagged for an engineer | 3, moderate |

**Checked before printing.** [`check-card.mjs`](check-card.mjs) renders the card at camera resolutions,
adds paper grey and sensor noise, and measures each crack with the web demo's pipeline, which is
parity-tested against the app. At 3, 5 and 10 pixels per millimetre every crack lands in its category,
and from crack B up every width is within 0.33 mm. Crack A reads 0.53 to 0.67 mm: at 3 px per mm it
is only 1.5 px wide, and the app shows low confidence there, which is the cue to move closer.

The app samples camera frames at 480 px across, so framing about 150 mm of wall gives about 3 px per mm.
For crack A, frame it closer.

## Blind tile board

A 3×3 board of 300 mm floor tiles on 12 mm plywood. Lay seven tiles on a full bed of tile adhesive and
two over voids: before laying those two, cut a 150 mm square out of the middle of the adhesive bed under each
tile. Mark the hollow positions on the underside only. Let it cure 24 hours. Bring a spare board.

Thattu should mark exactly the two void tiles **HOLLOW** after three calibration taps on a known-solid tile.

## Ponding tray

A 600 × 600 mm tray of floor tiles with a drain hole near one edge and a shallow dip (a 3 mm shim under
one corner tile, away from the drain). Thattu's slope test should report the fall toward the drain, and
the ponding test should show poured water collecting at the dip instead of reaching the drain.

## Tamper test

No hardware. Seal a report in the vault, share the `.thattu.json` file to a laptop, open
[verify.html](https://srijamalhar.github.io/thattu/verify.html) and let a juror edit any number in the file.
The seal stops verifying and the first broken record is named.
