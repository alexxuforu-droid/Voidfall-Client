# Changelog

## [Unreleased] — Voidfall 4.1

### Added

- Snapshot-backed Status dashboard module counts and active-module rows.
- Profile save/load failure feedback so the UI no longer reports false success.
- Simplified the module adapter's persistence helper after the UI boundary cleanup.
- Module command suggestions for every registered module.
- Forgiving module lookup for names such as `Kill Aura`, `kill_aura`, and `killaura`.
- Clear visible-versus-active counts in the module screens and filtered module command output.
- Launcher single-instance locking with stale-lock recovery.
- SHA-256 content verification and atomic staging for the selected client jar.
- Launcher regression tests for stale same-size jars and idempotent staging.

### Fixed

- QA focus-ring check now tracks the reducer-backed `focusIndex` contract.
- A same-size stale client jar could remain in the instance mods folder.
- Module category cards hid the useful `0 active` state when nothing was enabled.
