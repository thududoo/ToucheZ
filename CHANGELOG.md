# Changelog

## [v1.0.1] - 2026-12-13

### Fixed
- **Slow press & slow release tracking (`ForceEngine`)**:
  - Stopped updating the ambient pressure baseline while screen touch pointers are active, preventing slow presses and light holds from dragging `P₀` upward.
  - Integrated pressure continuously during touch and tightened the touch-quiet rest gate (`0.45 s` window sustained for `0.35 s`, default `±0.025 hPa`) so gradual presses are not wiped out while motionless light rests still settle cleanly.
  - Gated post-release residual bleeding on `releaseStopped` using the smoothed `300 ms` force slope so gradual releases track smoothly down instead of dropping to `0` early.
  - Restricted fast `releaseLpTauSec` low-pass switching to fast-release recovery or settled post-release residuals so gradual releases preserve 2-pole lead-lag cancellation.
- **Calibration & settings migration**:
  - Updated `CalibrationResult.applyTo` to scale `touchQuietPressureHpa` (`0.015–0.045 hPa`) for the tighter window.
  - Bumped the `touch_quiet_dp_v2` preference key in `SettingsRepository` and adjusted the `Touch Quiet Gate` slider range (`0.01–0.15 hPa`) in `SettingsScreen`.

### Tests
- Added `RawData5_slowpressrelease.csv` fixture and unit tests in `ForceEngineTest` covering slow releases from hard presses, very slow press/release cycles, and `RawData5` playback.

## [v1.0.0] - 2026-12-12

### Added
- Initial open-source GPLv3 release of **ToucheZ** (formerly Z Touch) with 2-pole leak & transient force reconstruction, 5-point spatial stiffness calibration, adaptive baseline tracking, bezel squeeze detection, Material You UI, and signed GitHub Release APK workflow.
