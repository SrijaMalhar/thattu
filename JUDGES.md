# Judging Thattu in two minutes

No account, no sign-up, no internet. If you have five minutes instead of two, do all three steps.

<img src="docs/assets/install-qr.svg" alt="QR code: latest Thattu release on GitHub" width="160" align="right">

## Install

Scan the QR code, or open **[the latest release](https://github.com/SrijaMalhar/thattu/releases/latest)**
on an Android 10 or newer phone and open `thattu-v0.2.0-round2.apk`.

- Android may ask you to allow installs from your browser or file manager. Allow it for this install.
- If Play Protect warns about an unknown developer, choose **More details, then Install anyway**,
  or install from a computer with `adb install thattu-v0.2.0-round2.apk`.
- Check the file if you like: `sha256sum -c SHA256SUMS.txt` with the checksum file from the same release.
- It cannot upload anything: `aapt2 dump permissions thattu-v0.2.0-round2.apk | grep INTERNET` prints nothing.

## The two-minute path

1. **Airplane mode on, then open Built for iQOO 16** (first card on the home screen).
   It reads the chip, sensors, cameras, microphone path and key store, rates each Thattu test on this
   phone, and **Run live test** measures the real motion-sensor rate and tap analyses per second.
2. **Tap test.** Calibrate with 3 taps on a tile you know is solid, then knock on a few tiles with a
   knuckle or a coin. Each verdict comes with why bars, and is sealed into the evidence vault.
3. **Break the seal.** Open the [report verifier](https://srijamalhar.github.io/thattu/verify.html), press
   **Try a sample report**, then **Edit a record**: the seal stops verifying and names the broken link.
   Or open **Evidence vault** in the app and share the sealed PDF with its QR code.

## No Android phone at hand

- [Live web demo](https://srijamalhar.github.io/thattu/): the same tap analysis on a blind 3 × 3 board,
  slope, crack and ponding tests, and the evidence vault.
- [60-second verifier tour](https://srijamalhar.github.io/thattu/walkthrough.html): runs by itself.

## What has run where

The README's [What's real](README.md#whats-real) table marks every instrument as tested on a phone,
tested on the computer, or planned. Real-phone numbers are left as "pending" until measured, never estimated.
The hollow-tile accuracy bar for the finale was fixed in advance: [kill test](docs/kill-test.md).
