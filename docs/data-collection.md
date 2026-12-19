# Tap data collection

The tap model is only as good as its recordings. These rules keep the data clean and the
cross-validation honest.

## What to record

- **Solid:** tiles that are firmly bonded. Confirm by tapping with a coin and by a second person listening.
- **Hollow:** tiles that sound drummy to a coin tap, or a test board with tiles laid over a deliberate void.
- Cover several floor types: vitrified, ceramic, granite, marble and wall tiles.

## Record with the app (easiest)

Open **Record taps** in the app. Pick solid or hollow, type the floor type, room and tile, press
**Start recording**, tap 5–10 times and press **Stop and save**. The app:

- records raw 48 kHz mono audio (the `UNPROCESSED` source where the phone has it) and counts taps live;
- refuses to save a recording with fewer than 5 taps, and stops on its own after 30 seconds;
- names the file by the rules below and writes your note, the tap count and the audio source beside it;
- shows how far you are from the minimum below and what to record next.

**Share dataset** sends one zip. Unzip it inside `ml/` and train:

```bash
cd ml
unzip ~/Downloads/thattu-taps-*.zip        # creates data/solid and data/hollow
python -m thattu_ml.train --data data --out runs/tap_model.json
cp runs/tap_model.json ../app/src/main/assets/tap_model.json   # bundle it in the next build
```

## How to record (any recorder)

1. Use the phone that will run the app, held 10–20 cm above the tile, microphone side down.
2. Record WAV at 48 kHz, mono, with no noise suppression or automatic gain if the recorder allows it.
3. Tap with the same object each time (a ₹5 coin edge), 5–10 taps per recording, about one second apart.
4. One recording covers one tile only. Name it `<floor>_<room>_<tile>_<date>.wav`.
5. Note anything unusual (fan running, traffic) in a text file with the same name.

## Balance

Aim for at least 20 recordings of each label across at least 3 floor types before trusting the
cross-validation figure. Keep a few recordings from a building the model has never seen for a final check.
