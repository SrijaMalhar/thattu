# Finale plan: 30 hours on the iQOO 16

The grand finale is a 30-hour build on the iQOO 16, ending in live pitches. HackTracker records battery,
heat, memory, CPU and GPU load, frame rate, phone features used and AI agent behaviour during the build.
This plan keeps the build honest, measurable and calm.

For the exact build, sign and install commands, see the [finale runbook](finale-runbook.md).

## What arrives built vs what we build on site

| Arrives from the prototype round (Dec 16–20) | Built on the iQOO 16 during the finale |
| --- | --- |
| Tap detection, features and calibrated scorer (`core`) | Tap model trained on finale-week recordings, running on the NPU |
| Floor slope with 180° reversal and drain check | AR heat-map: taps anchored to the real floor with ARCore |
| Evidence chain, Keystore seal, QR report | On-device LLM agent that picks the next test and speaks Kannada, Hindi and English |
| RERA clock, notice and WorkManager reminder | Crack and damp detection with the camera |
| Compose app shell, Room storage, live web demo | Ponding test with camera flow tracking, final report polish |

## Rules for a clean HackTracker trace

- **Sensors on demand only.** Microphone, gravity sensor and camera run during a test and stop the moment it ends.
- **No busy loops.** Audio is processed in chunks as it arrives; the UI never polls.
- **NPU before CPU.** Models run through LiteRT with the NPU delegate; CPU is the fallback, never the default.
- **Unprocessed audio.** Use the `UNPROCESSED` audio source where the phone supports it, so noise suppression never eats a tap.
- **One background job.** Only the day-30 RERA reminder runs in the background, through WorkManager.
- **Measure ourselves.** Profile each model on the device (latency, memory) and keep the numbers for the pitch.

## Hour by hour

| Hours | Focus | Done when |
| --- | --- | --- |
| 0–2 | Set up the iQOO 16: developer options, wireless debugging, install the prototype build, record a baseline battery and heat reading | App runs on the phone, baseline noted |
| 2–6 | Record solid and hollow taps on the venue floor and the demo board, retrain, convert to LiteRT, run on the NPU | Tap model beats the baseline scorer on held-out recordings |
| 6–11 | AR heat-map: anchor each tap to a floor position and paint the result in the camera view | Juror can tap anywhere and see the map fill in |
| 11–16 | On-device agent with a fixed toolset; voice prompts in three languages | Agent completes a full room without a screen tap |
| 16–18 | Rest | |
| 18–22 | Crack and damp detection, ponding test | Crack width within a millimetre of a ruler on the test card |
| 22–26 | Report: snag list, RERA notice, QR seal; end-to-end run on the demo board | Two clean full rehearsals |
| 26–28 | Profiling pass: battery, heat, memory; fix the worst offender | Numbers recorded for the pitch |
| 28–30 | Freeze, pitch rehearsal, demo board and backups ready | Build frozen on time |

## Demo kit to bring

- 3×3 tile board with two tiles laid over voids, plus a spare board
- Tiled tray with a slight dip for the ponding test, and a mug
- Cracked sample with a printed marker
- Coins for tapping, a ruler, a power bank
- The live web demo open on a second phone as a fallback
