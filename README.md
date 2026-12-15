<div align="center">

<img src="docs/assets/banner.svg" alt="Thattu: Tap. Prove. Fix. Your phone becomes a home inspector that hears what's behind your walls." width="100%">

<br/>

[![Android](https://img.shields.io/badge/Android-Kotlin%20%2B%20Compose-3DDC84?logo=android&logoColor=white)](#5-system-design)
[![On-device](https://img.shields.io/badge/runs-100%25%20on%20device-2BB5A3)](#11-privacy-and-limits)
[![Evidence](https://img.shields.io/badge/evidence-SHA--256%20chain%20%2B%20ECDSA%20P--256-F5B700)](#7-evidence-you-can-verify)
[![Tests](https://img.shields.io/badge/tests-86%20across%203%20languages-6E56CF)](#9-verification)
[![Track](https://img.shields.io/badge/iQOO%20Builders%20Cup-Smart%20Living-0F2C35)](#1-the-problem-the-law-is-on-the-buyers-side-the-evidence-isnt)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue)](LICENSE)

### Your phone becomes a home inspector that hears what's behind your walls.

**Thattu** (ತಟ್ಟು, "tap" in Kannada) turns the sensors in an ordinary Android phone into measuring instruments.<br/>
It finds defects in a new flat, turns each finding into signed evidence, and runs the RERA repair process until the builder fixes it.

**Detect** → **Prove** → **Enforce**

[Try it in 60 seconds](#0-verify-it-in-60-seconds) · [System design](#5-system-design) · [The instruments](#6-the-instruments) · [Evidence](#7-evidence-you-can-verify) · [Decisions](#8-engineering-decisions) · [Roadmap](#10-roadmap)

</div>

---

## 0. Verify it in 60 seconds

Don't take this README's word for anything. Three checks; the first two need only a browser:

| # | Check | Where | What you should see |
|---|---|---|---|
| 1 | Find the two hollow tiles on a blind 3×3 board | [Live demo](#12-run-it) → **Tap test** | The heat-map marks the two tiles over voids |
| 2 | Edit one evidence record after it has been sealed | Live demo → **Evidence** | The QR seal stops verifying, and the broken link is named |
| 3 | Run every rule that makes a decision | `./gradlew :core:test` · `pytest` · `node --test` | 86 tests across Kotlin, Python and JavaScript |

<img src="docs/assets/demo-preview.png" alt="Thattu live demo: blind tile board, floor slope and signed evidence vault" width="100%">

---

