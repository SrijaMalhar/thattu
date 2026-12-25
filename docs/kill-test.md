# Hollow-tile kill test

A pass bar written down **before** the test is run, so the result cannot be bent to fit it.
It runs on the iQOO 16 at the finale. Whatever the outcome, the numbers go into the README's
"Measured on a real phone" table, pass or fail.

## The bar

| | Tiles | Pass when |
|---|---|---|
| Tiles over a known void | 20 | **at least 18 of 20** are called hollow |
| Solid tiles | 20 | **no more than 2 of 20** are called hollow (false alarms) |

Both lines must pass. A "check by hand" (unsure) verdict counts as a **miss** on a hollow tile and
is **not** a false alarm on a solid one; unsure verdicts are reported separately so they cannot hide.

For reference, the same scorer on 200 simulated blind boards found 400 of 400 voids with 6 false
alarms in 1,400 solid taps (`docs/demo/test/board.test.js`). Simulation is not a floor, which is why
this test exists.

## Setup

1. **Tiles.** 40 identical floor tiles, 300 × 300 mm or larger, laid on a bed the same way.
2. **Voids.** For 20 of them, leave a known void under the centre: no adhesive over a 100 × 100 mm
   patch (a cardboard square on the bed before laying works). Mark nothing on the top face.
3. **Blind order.** A third person shuffles the tile numbers 1 to 40 and writes which ones have voids
   on a sheet that goes face down in an envelope. The person tapping never sees it.
4. **Phone.** iQOO 16 in airplane mode, Thattu from the tagged release, volume of the room recorded
   with the app's own noise check.

## Run

1. Calibrate on a tile known to be solid, outside the 40: 3 taps, as the app asks.
2. For each tile 1 to 40, in order: tap 3 times near the centre and take the app's verdict.
   The app seals every verdict into the evidence vault as it goes.
3. Export the sealed report (`.thattu.json` and PDF) before opening the envelope.
4. Open the envelope and score the table above.

## Publish

- The sealed report file goes into the repo next to this page, so anyone can re-verify it at
  [verify.html](https://srijamalhar.github.io/thattu/verify.html) and see that no verdict was edited after the
  envelope was opened (the chain head and trusted-time anchor come before the scoring).
- The result line goes into the README, including if the test fails.
