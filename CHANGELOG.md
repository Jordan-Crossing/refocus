# Changelog

All notable changes to Refocus are recorded here. Each release on GitHub uses the matching section below as its release notes.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow [Semantic Versioning](https://semver.org/).

## [Unreleased]

## [1.0.0] - 2026-11-28

### Added
- Choose any app with a launcher icon to open automatically each time you unlock your phone.
- Adjustable launch delay (0–1000 ms) so the unlock animation can finish before the app opens.
- Experimental **Pre-launch on Screen Off** option, which opens the app when the screen turns off so it's ready the moment you unlock.
- **Test Launch Now** button to check the selected app opens correctly.
- Low-priority "Refocus Active" notification showing which app will open. Tap it to go to settings.
- Starts again automatically after a reboot if auto-launch was on.
- Optional prompt to exclude Refocus from battery optimisation, for reliable background running.
- Works fully offline: no internet permission, no analytics, and settings stay in private storage on the device.
