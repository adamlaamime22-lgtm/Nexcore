NEXCORE — Hybrid Root & Shizuku Gaming Control Mini OS
NEXCORE is a fullscreen landscape Android gaming console and hardware-tuning Mini OS built in Jetpack Compose. It unifies kernel-level Root controls (libsu) with framework-level Shizuku Binder/ADB controls (dev.rikka.shizuku:api) to deliver live hardware telemetry, per-game performance profiles, thermal/charging overrides with a 50°C safety auto-restore, aggressive RAM & background process cleanup, and a persistent draggable in-game Floating HUD.
User Review & Critical Decisions
Confirmed Choices from Clarification & Environment State
All core UX flows and safety policies below incorporate your confirmed preferences. Because Firebase setup was declined, the AI Tuning & Kernel Diagnostic Advisor will run through an isolated AiRepository interface backed by clearly labeled local placeholder responses with an in-app notice explaining that live Gemini AI analysis requires enabling Firebase.
Confirmed Decision 1 — Landscape Console Layout: Carousel console with a persistent live telemetry top dock, centered hero game card with quick-launch and per-game profile controls, and quick-access navigation rail/tabs for Hardware Tuning, RAM & Whitelist, AI Advisor, and Floating HUD.
Confirmed Decision 2 — Floating In-Game HUD: Persistent SYSTEM_ALERT_WINDOW foreground service featuring a draggable side-edge pill handle that expands into a sleek cyberpunk tactical drawer (live FPS, CPU/Battery °C, RAM %, AUTO/HIGH/MAX switch, DND, Thermal Override, and RAM Flush).
Confirmed Decision 3 — Thermal & Bypass Charging Safety Guard: Kernel thermal override and bypass charging require an explicit safety confirmation dialog before activation and automatically restore stock thermal limits and charging rules if battery or SoC temperature reaches 50°C.
Confirmed Decision 4 — Background App Cleanup Policy: "Boost & Launch" executes am force-stop on all non-whitelisted background user apps by default, with an interactive per-app or global toggle to also apply pm suspend (with automatic pm unsuspend restore when exiting a game session).
Environment Decision — AI Tuning Advisor: Routed via AiRepository with a local rule-based/sample placeholder implementation and a clear in-app banner noting Firebase AI Logic is required for live Gemini tuning insights.
1. Overview & Core Concept
What It Does: Transforms an Android smartphone or gaming handheld into a dedicated landscape console (sensorLandscape) that discovers installed games, monitors real-time SoC thermals/clocks/power draw, applies tiered performance profiles (AUTO, HIGH, MAX), freezes/stops non-essential background apps around a user-curated whitelist, and overlays a live tactical HUD during gameplay.
Target Audience / Persona: Enthusiast mobile gamers, rooted and Shizuku power users who want deterministic frame pacing, manual CPU/GPU/display locks, and instant in-game telemetry without leaving their game.
Key Value: Combines the deep /sys & /proc hardware authority of libsu Root with the clean framework APIs of Shizuku (cmd game, pm suspend, wm size/density, refresh rate locks) in one resilient engine with automatic single-privilege fallback.
2. User Experience & Visual Design
Key User Flows
Startup & Dual-Privilege Handshake:
On launch, NEXCORE initializes Shell.getShell() (Root) and binds Shizuku listeners (Shizuku.requestPermission() + bindUserService), displaying live dual-badge status (ROOT ACTIVE / SHIZUKU ACTIVE / HYBRID MODE / FALLBACK) in the top telemetry bar.
Missing runtime permissions (SYSTEM_ALERT_WINDOW, PACKAGE_USAGE_STATS, ACCESS_NOTIFICATION_POLICY, WRITE_SETTINGS) are surfaced via a clean non-blocking Permission Readiness drawer with one-tap deep links into Android settings.
Carousel Console & Quick Deep Scan:
Users swipe a horizontal snap-carousel of detected games rendered with cyberpunk hero artwork and per-game profile badges (AUTO, HIGH, MAX, target FPS, refresh rate).
Tapping Quick Deep Scan runs a parallel hardware & package sweep: enumerating installed games, probing /sys/devices/system/cpu/cpu*/cpufreq/, detecting Adreno (kgsl-3d0) or Mali GPU nodes, scanning /sys/class/thermal/thermal_zone*, and reporting current governors and privilege state.
Boost & Launch + Game Session:
Tapping BOOST & LAUNCH triggers the Hybrid Engine: drops caches & tunes VM/I/O (Root), sets CPU/GPU clocks for the selected profile (Root), force-stops/suspends non-whitelisted apps (Shizuku or Root fallback), configures cmd game mode performance & refresh rate lock (Shizuku or Root fallback), enables DND if toggled, starts the Floating HUD edge dock, and launches the game.
Hardware Tuning & Thermal Safety:
Dedicated tuning panel exposes CPU cluster governor/frequency readouts, Adreno/Mali GPU power levels, I/O scheduler & vm.swappiness controls, display refresh rate (60/90/120/144 Hz) and resolution/DPI scaling (wm size/wm density with 10-second confirmation & auto-restore), plus the guarded Thermal Override and Bypass Charging toggles with the 50°C auto-restore watchdog.
Smart RAM & Whitelist Manager:
Searchable list of installed user apps showing live RAM footprint and running state. Essential communication/audio apps (e.g., WhatsApp, Discord, Spotify) can be pinned to the Keep-Alive Whitelist, while non-whitelisted apps can be marked for force-stop or pm suspend and flushed on demand.
Floating In-Game HUD (FloatingHudService):
Minimized as a semi-transparent glowing crimson/cyan edge tab draggable along screen edges; tapping expands a compact tactical card over any running game with live Choreographer/SurfaceFlinger FPS, CPU/Battery °C, RAM %, instant AUTO / HIGH / MAX pills, DND toggle, Thermal Override toggle (with safety guard), and one-tap RAM Flush.
Visual Identity & Theme
Aesthetic Direction: RedMagic / Cyberpunk Tactical Mini OS — sharp chamfered/angular card borders, subtle scanline/grid Canvas depth, glowing status indicators, and zero generic rounded-white boilerplate.
Color Palette & Mood:
Background / Void Canvas: Obsidian #07080D and Carbon Surface #10131C
Elevated Glass Panels: #171C28 with 1dp #262E42 hairline borders
Primary Accent: Crimson Pulse #FF1E38 (MAX mode, active boost, critical alerts)
Secondary Accent: Electric Cyan #00F0FF (Shizuku link, live telemetry readouts, HIGH mode)
Semantic Accents: Matrix Mint #00FF88 (optimal status, AUTO mode, Root active), Amber Hazard #FFB800 (thermal warnings, 50°C guard)
Typography & Hierarchy:
Display / Headers: Rajdhani (sharp, geometric tech condensed)
Body / UI Controls: Space Grotesk (clean modern legibility in compact landscape panels)
Numeric Telemetry & Clocks: JetBrains Mono (tabular-nums alignment for °C, MHz, W, Hz, FPS, and RAM %)
Component Styling & Layout:
Strict sensorLandscape fullscreen layout respecting WindowInsets.safeDrawing so camera cutouts and gesture bars never clip the top telemetry dock or bottom carousel controls.
Custom adaptive launcher icon and bundled cyberpunk hero backdrop artwork generated for the console canvas.
3. Key Product Decisions & Trade-Offs
Decision 1 — Hybrid Privilege Orchestration (HybridPrivilegeCoordinator):
Chosen Approach: Maintain independent Root (libsu Shell.getShell()) and Shizuku (dev.rikka.shizuku:api + bindUserService AIDL IShizukuShellService) channels coordinated by a unified command router.
Why: Shizuku v13.1.5 deprecates Shizuku.newProcess() in favor of bindUserService(), providing stable Binder IPC for framework commands (cmd game, pm suspend, settings put, wm). Meanwhile libsu provides fast persistent root shell streams for /sys and /proc kernel tuning. If either layer is absent, the coordinator transparently routes framework commands through su or skips kernel-only writes without crashing.
Alternatives Considered: Using deprecated Shizuku.newProcess() or Root-only execution; rejected for deprecation risk and loss of Shizuku-only compatibility.
Decision 2 — 50°C Thermal Watchdog & Stock State Snapshot:
Chosen Approach: Snapshot original CPU governors, min/max frequencies, GPU power levels, thermal/charging flags, and wm display metrics before applying HIGH or MAX overrides, paired with a coroutine watchdog polling thermal/battery sensors every 2 seconds.
Why: If the user enables Thermal Override or Bypass Charging (after passing the safety warning dialog), crossing 50°C automatically reverts thermal limits and charging nodes to stock values and notifies the HUD/console. Exiting a game session or switching back to AUTO cleanly restores all snapshots.
Decision 3 — Local Persistence via DataStore Preferences & Room:
Chosen Approach: Store per-game profiles (AUTO/HIGH/MAX, target FPS, refresh rate, resolution scale), the RAM Keep-Alive Whitelist, pm suspend preferences, and default global settings locally on-device using DataStore/Room.
Why: Device hardware paths, installed games, and whitelist rules are strictly local to the physical device and must work offline instantaneously on game launch without cloud sign-in.
Decision 4 — AI Tuning Advisor (AiRepository Placeholder):
Chosen Approach: Define an AiRepository interface feeding an interactive AI Tuning Advisor panel inside the console, implemented with a clearly labeled placeholder provider that simulates structured hardware tuning recommendations based on current telemetry and shows a prominent notice that live Gemini gemini-4-carbon high-thinking diagnostics require Firebase AI Logic.
Why: Preserves full app architecture and adheres to the declined-Firebase policy without embedding API keys or broken REST stubs.
4. Technical Architecture & Data Strategy
Architecture & Component Diagram
Code
┌──────────────────────────────────────────────────────────────────────────────┐
│                         NEXCORE LANDSCAPE MINI OS                            │
│  ┌────────────────────────────────────────────────────────────────────────┐  │
│  │  Top Telemetry Dock (CPU/Bat °C, W, RAM%, Cluster MHz, Hz, Root+Shiz)  │  │
│  └────────────────────────────────────────────────────────────────────────┘  │
│  ┌──────────────┐  ┌──────────────────────────────────────────────────────┐  │
│  │  Left Rail   │  │  Active Console Viewport (Carousel / Tuning / RAM /  │  │
│  │  Navigation  │  │  Deep Scan / AI Advisor [Placeholder])               │  │
│  └──────────────┘  └──────────────────────────────────────────────────────┘  │
└───────────────────────────────────────┬──────────────────────────────────────┘
                                        │ StateFlow / Intents
┌───────────────────────────────────────▼──────────────────────────────────────┐
│                       GameControlViewModel & Session Engine                  │
│   • Snapshot/Restore Guard   • 50°C Thermal Watchdog   • Profile Orchestrator│
└───────────────┬───────────────────────┬──────────────────────────┬───────────┘
                │                       │                          │
   ┌────────────▼──────────┐ ┌──────────▼───────────┐ ┌────────────▼──────────┐
   │      RootEngine       │ │    ShizukuEngine     │ │   TelemetrySampler    │
   │  (libsu 6.0.0 Shell)  │ │ (Shizuku 13.1.5 AIDL │ │  /sys/class/thermal   │
   │  • CPUfreq clusters   │ │  UserService)        │ │  /sys/class/power_sup │
   │  • Adreno/Mali GPU    │ │  • cmd game mode/fps │ │  /proc/meminfo & cpu  │
   │  • Thermal & Charging │ │  • min/peak refresh  │ │  BatteryManager       │
   │  • VM drop_caches/IO  │ │  • wm size / density │ │  Display.Mode Hz      │
   │  • Framework fallback │ │  • am force-stop/pm  │ │                       │
   └───────────────────────┘ └──────────────────────┘ └───────────────────────┘
                │                       │                          │
                └───────────────────────┼──────────────────────────┘
                                        ▼
                       ┌────────────────────────────────┐
                       │      FloatingHudService        │
                       │ (SYSTEM_ALERT_WINDOW Overlay)  │
                       │ • Edge Dock -> Quick Controls  │
                       │ • Live FPS, °C, RAM%, Boost    │
                       └────────────────────────────────┘
Data Model & State
PrivilegeState: Tracks rootAvailable, rootGranted, shizukuRunning, shizukuGranted, shizukuUserServiceBound, and computed HybridMode (FULL_HYBRID, ROOT_ONLY, SHIZUKU_ONLY, UNPRIVILEGED).
TelemetrySnapshot: Immutable state emitted every second containing cpuTempC, batteryTempC, batteryCurrentMa, batteryWattageW, ramUsedPercent, ramFreeMb, cpuClusters (cluster index, governor, current/min/max MHz), gpuFreqMhz, gpuLoadPercent, currentRefreshRateHz, activeThermalZones, and ioScheduler.
PerformanceProfile (AUTO, HIGH, MAX) & GameConfig: Per-package profile stored locally (packageName, displayName, profile, targetFps, targetRefreshHz, resolutionScalePercent, enableDnd, enableThermalOverride, enableBypassCharging, autoBoostOnLaunch).
WhitelistEntry & DeepScanReport: Installed non-system apps with isWhitelisted, suspendInsteadOfStop, estimatedRamMb, and isRunning; plus DeepScanReport aggregating detected games, thermal zones, CPU/GPU kernel paths, and privilege diagnostics.
HardwareSnapshot: Captured baseline values before applying HIGH/MAX, ensuring safe restoration on exit or thermal trigger.
Interactive Component & State Mapping
Startup & Permission Bar: Triggers HybridPrivilegeCoordinator.initialize() on launch; clicking privilege chips re-requests Root (Shell.getShell()) or Shizuku (Shizuku.requestPermission(0)), and clicking missing Android permissions launches the corresponding system settings intent (ACTION_MANAGE_OVERLAY_PERMISSION, ACTION_USAGE_ACCESS_SETTINGS, ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS, ACTION_MANAGE_WRITE_SETTINGS).
Game Carousel & Profile Selector: Selecting a game updates selectedGamePackage; toggling AUTO/HIGH/MAX or per-game Hz/FPS persists to local storage and updates the preview card; tapping BOOST & LAUNCH runs background cleanup -> kernel profile -> framework cmd game & refresh rate -> DND -> starts FloatingHudService -> launches the game intent.
Quick Deep Scan Sheet/Tab: Pressing Quick Deep Scan runs DeepScanUseCase across PackageManager, /sys/devices/system/cpu, /sys/class/kgsl / mali nodes, /sys/class/thermal, and privilege probes, animating progress and rendering an expandable diagnostic matrix.
Hardware Tuning & Thermal Safety Dialog: Changing CPU/GPU/VM/I/O or Display (wm size/wm density + refresh rate) dispatches to HybridPrivilegeCoordinator (RootEngine / ShizukuEngine). Toggling Thermal Override or Bypass Charging opens a mandatory warning confirmation dialog; once enabled, the 50°C watchdog continuously monitors cpuTempC and batteryTempC, auto-restoring stock values and posting an alert if >= 50.0°C.
RAM & Whitelist Manager: Searching/filtering installed apps updates the visible list; toggling a whitelist switch saves immediately; pressing Flush RAM Now executes sync; echo 3 > /proc/sys/vm/drop_caches (Root) + am force-stop / optional pm suspend on non-whitelisted apps (Shizuku/Root) and displays reclaimed MB.
Floating HUD Overlay: FloatingHudService binds a WindowManager Compose/View overlay (TYPE_APPLICATION_OVERLAY, FLAG_NOT_FOCUSABLE) with drag physics on the edge pill, expanding on tap to expose live FPS (Choreographer), °C, RAM %, AUTO/HIGH/MAX selector, DND toggle, Thermal Override toggle (with confirmation & 50°C guard), RAM Flush, and Stop/Return to NEXCORE.
AI Tuning Advisor Tab: Accepts user hardware/game optimization queries, calls AiRepository.analyzeSetup(telemetry, gameConfig, query) (backed by the placeholder implementation), and displays structured profile recommendations alongside the Firebase requirement notice.
