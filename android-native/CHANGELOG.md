# Changelog

All notable changes to the GaGa Chat native Android app are documented here.
The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and
the project adheres to [Semantic Versioning](https://semver.org/).

## [Unreleased]

### Changed
- Replaced the previous app mark with the approved GaGa master logo: white
  speech-bubble G and GaGa wordmark on the vivid green #00C300 field.
- Updated adaptive launcher foreground/background and monochrome assets using
  scalable vector resources; retained Android's adaptive mask.
- Updated splash, welcome, login and registration brand headers to use the
  complete logo artwork without a duplicated GaGa wordmark.
- Increased the in-app brand mark sizing and simplified its entrance animation.
- Updated Play icon and density-icon generation scripts to use the same vector
  master asset.

### Notes
- Play Console artwork and physical-device launcher appearance still require
  visual verification from a successful release build.

## [2.9.2] — versionCode 85

**Correctness release. No new screens, no schema change.** Ships the twelve fixes
from the five-area review pass (`docs/REVIEW_PASS_2026-12-06.md`) and bumps the
version so the in-app updater can offer them. Full notes: `docs/RELEASE_2.9.2.md`.

### Fixed
- **A failed send destroyed the draft and the reply target.** `send()` cleared
  both before dispatching and restored neither on failure, so a message written
  as a reply came back as a bare message — or the composer was simply empty.
  Both are restored, guarded so a late failure cannot overwrite new typing.
