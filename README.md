<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher_round.webp" width="120" height="120" alt="ToucheZ App Icon" />
</p>

<h1 align="center">ToucheZ</h1>

<p align="center">
  <strong>Barometric 3D Touch for modern water-resistant Android phones.</strong>
</p>

<p align="center">
  <a href="https://github.com/thududoo/ToucheZ/releases">Download Latest APK (GitHub Releases)</a>
</p>

Most modern water-resistant phones are partially airtight and already include a built-in barometer (`Sensor.TYPE_PRESSURE`). Pressing on the display flexes the glass slightly inward, compressing the internal air volume and creating a short-lived pressure spike before air leaks out through vents and seals. **ToucheZ** reconstructs sustained relative touch force (`0–255`), detects bezel squeezes, and drives 3D Touch-style interactions (Peek & Pop, Quick Actions, cursor trackpad, and pressure-sensitive creative controls) without requiring dedicated screen force hardware.

---

## How It Works

### 1. Leak & Transient Compensation (`ForceEngine`)
When a finger depresses the screen by force $x(t)$, the internal pressure anomaly $\Delta P(t) = P(t) - P_0$ leaks exponentially with chassis time constant $\tau$:

$$
\frac{d(\Delta P)}{dt} + \frac{\Delta P}{\tau} = \frac{dx}{dt}
$$

Integrating rearranges this into the exact unleaked reconstruction:

$$
y_{\text{raw}}(t) = \Delta P(t) + \frac{1}{\tau}\int \Delta P(t)\,dt
$$

A second-stage lead-lag transient filter (`TransientAlphaMap`) compensates for fast local pocket equalization and heating spikes so a steady hold stays flat instead of sagging, while a fast release low-pass filter and light-rest / post-release bleed keep non-lifting releases clean near zero.

### 2. Spatial Screen Stiffness Compensation (`SpatialMap`)
Display glass flexes more easily near the center than near rigid corners and edges. A smooth 5-point 2D surface $g(u, v)$ maps normalized screen coordinates $(u, v) \in [0, 1]^2$ to local stiffness so pressing corners or center yields consistent relative `0–255` output.

### 3. Adaptive Baseline Tracking (`BaselineTracker`)
Barometer baselines slowly drift with weather and HVAC pressure changes and include quantization noise. ToucheZ offers four modes (`Static`, `Moving Avg`, `Pre-Touch 500ms`, and default `Hybrid`) using windowed robust linear regression over `PressureHistory`:
- Slow drift is absorbed only when pressure stays flat (`IDLE` slope & range thresholds).
- Large step shifts (such as climbing stairs or switching rooms) re-lock after stillness.
- Optional quiet-validated pre-touch snapping refreshes $P_0$ just before touch-down while protecting rapid double-taps from biasing ongoing leak tails.

### 4. Auto-Calibration (`CalibrationController`)
Because every phone chassis has a different seal rate $\tau$, glass stiffness profile, and barometer noise floor, the **Calibrate** tab guides you through a 5-point routine (four corners + center):
1. Measures ambient baseline $P_0$ and sensor noise $\sigma$.
2. Waits for a firm hold on each target and runs a **3-stage settle check** (pressure floor, derivative flatness, and hold timeout).
3. Captures clean release tails hands-off to fit $\tau$, 5-point spatial sensitivity `SpatialMap`, and transient factor `TransientAlphaMap`.
4. `CalibrationResult.applyTo(...)` automatically tunes deadzone, idle stillness gates, quiet-touch bleed, and bezel-squeeze thresholds for your device.

### 5. Bezel Squeeze Detection
Squeezing the side rails bows the frame in the opposite direction of a screen press, creating a **negative** $\Delta P$ pulse while zero screen pointers are active (`EngineState.SQUEEZE_ACTIVE`).

---

## App Features

- **Meter (`MeterScreen`)**: Real-time `0–255` force arc gauge, raw $\Delta P$ vs. reconstructed force waveform plot, spatial gain multiplier readout, leak constant $\tau$, and manual baseline re-zero.
- **Interactive Demos (`DemoScreen`)**:
  - **Peek & Pop (`PeekPopDemoScreen`)**: Multi-stage 3D Touch preview card (Peek Scale → Peek Lock → Quick Actions → Pop) plus a Force Press button and 3-stage indicator strip.
  - **Home Screen (`HomeScreenDemoScreen`)**: Force-press app icons to reveal contextual quick actions.
  - **Chat Threads (`MessengerDemoScreen`)**: Peek conversation threads before popping into full view.
  - **Keyboard Trackpad (`KeyboardTrackpadDemoScreen`)**: Press firmly on a virtual keyboard to turn it into a 2D cursor trackpad.
  - **Live Creative (`CreativeTouchDemoScreen`)**: Pressure-modulated brush stroke & interactive dial.
- **Calibrate (`CalibrationScreen`)**: Interactive 5-point full-screen target overlay with haptic & color cue when ready to release.
- **Settings (`SettingsScreen`)**: Material You theme & Dynamic Color controls, haptic feedback toggle, sampling rate (`Fastest` / `Game` / `UI`), baseline tracking mode, collapsible **Advanced Engine Parameters**, live debug telemetry, and **About & License**.

---

## Project Structure

```text
app/src/main/java/dev/forbesii/touchez/
├── MainActivity.kt                      # Edge-to-edge host, touch interception, bottom navigation
├── engine/                              # Pure-Kotlin DSP & state machines (JVM-testable)
│   ├── BaselineTracker.kt               # Static / Gated EMA / Pre-Touch 500ms / Hybrid trackers
│   ├── CalibrationController.kt         # 5-point 3-stage calibration & parameter fitting
│   ├── EngineModels.kt                  # EngineConfig, ForceSnapshot, TouchContact, modes
│   ├── ForceEngine.kt                   # Real-time 2-pole leak/transient/squeeze estimator
│   ├── PeekPopLogic.kt                  # 3-stage Peek/Lock/Actions/Pop state machine
│   ├── PressureHistory.kt               # Sliding time-window buffer & robust slope estimator
│   └── SpatialMap.kt                    # Smooth 5-point 2D spatial & transient surfaces
├── platform/                            # Android system integrations
│   ├── BarometerDataSource.kt           # SensorManager wrapper for TYPE_PRESSURE
│   ├── HapticsController.kt             # API 31+ VibrationEffect primitives & fallbacks
│   └── SettingsRepository.kt            # SharedPreferences persistence for EngineConfig
└── ui/
    ├── ForceViewModel.kt                # StateFlow orchestration between engine, sensor & UI
    ├── GpuRenderEffects.kt & PredictiveBack.kt
    ├── theme/Theme.kt                   # Material 3 / Material You dynamic color theme
    └── screens/                         # Meter, Demo (+ 5 demo subpages), Calibration, Settings
```

---

## Requirements & Building

Pre-built signed APKs are published on [GitHub Releases](https://github.com/thududoo/ToucheZ/releases).

- **Android Studio** (or Android SDK CLI tools)
- **JDK 17+**
- **minSdk 31** (Android 12) / **targetSdk 37**
- Physical water-resistant Android device with a hardware barometer (`Sensor.TYPE_PRESSURE`) for live force sensing

Run unit tests (pure JVM engine tests replay recorded barometer fixtures):

```bash
./gradlew testDebugUnitTest --console=plain
```

Build debug APK and run Android lint:

```bash
./gradlew assembleDebug lintDebug --console=plain
```

---

## Known Physical Limitations

Because ToucheZ infers force from ambient chassis pressure rather than a dedicated strain gauge:
- Non-waterproof or heavily vented devices may have a leak constant $\tau$ too short to reconstruct steady holds cleanly.
- Fast external pressure changes (elevators, doors slamming in small rooms, airplanes, wind gusts on vents) will trigger transient spikes until baseline tracking re-locks.

---

## Acknowledgments

This is an **AI-assisted project**. Credit to **Google Gemini** for helping design and refine the mathematical modeling, barometric signal-processing architecture, Android/Jetpack Compose implementation, and project documentation.

---

## License

Copyright © 2026 Forbesii Du.

ToucheZ is free software: you can redistribute it and/or modify it under the terms of the GNU General Public License as published by the Free Software Foundation, either version 3 of the License, or (at your option) any later version.

This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the [GNU General Public License v3.0](LICENSE) for full details.
