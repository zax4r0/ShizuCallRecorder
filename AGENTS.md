# AGENTS.md — ShizuCallRecorder

## UI Design & Code Quality Contract

This project strictly follows the shared specification in `my-designs`:
- Design System: `../my-designs/android.md`
- Code Quality & Architecture: `../my-designs/code-quality.md`
- Migration Audit: `../my-designs/migration-audit.md`

### Mandatory Rules (Do Not Violate)
0. **Guidance, Not Rigid Mockups:** The HTML studies and Hero/FloatingTabs examples in `my-designs` are **directional guidance**, not final screens to copy verbatim. Always design around each screen's real task with cleaner hierarchy — use Hero/FloatingTabs *only* where they genuinely help.
1. **Material 3 Expressive Native:** Use `MaterialExpressiveTheme`, `MotionScheme.expressive()`, `MaterialShapes`, `Icons.Rounded.*` / `Icons.AutoMirrored.Rounded.*`, and downloadable `Roboto Flex` + `Roboto Mono`.
2. **Tonal Separation — Zero Boxy Borders:** Never add `1.dp` `outlineVariant` borders to `ConnectedGroup` rows, Hero cards, or normal status pills. Use `surfaceContainerLow` + `3.dp` gaps (`AppSpacing.ConnectedGap`) + `24.dp` outer / `6.dp` inner corners.
3. **Exact Spacing Tokens:** Use `AppSpacing` (`16.dp` screen gutter, `24.dp` section gap, `20.dp` below hero/tabs, `16×14.dp` row padding, `40.dp` icon well, `48.dp` min touch target, `56.dp` primary action). No arbitrary dp literals outside `ui/theme/`.
4. **TopAppBar & Hero Discipline:** Max 1 borderless status pill in `TopAppBar`. Hero detail pill must stay 1 short line (`48.dp` bottom reserve above floating tabs). Derive hero badge color from theme (`tertiaryContainer` / `status.warningContainer`), never hardcoded `#FFE096`. Floating tab capsule uses `surfaceContainerHigh` + `4.dp` shadow in dark mode.
5. **Restrained Status Badges:** Do not put green `SAFE` pills on every normal toggle row. Show compact badges only for `Caution`, `High Risk`, or non-default states.
6. **File-Size Limit:** Target `120–260` lines/file. Soft ceiling `350` lines. **Hard max `400` lines** — split screens into `ui/screens/<feature>/{Screen,Sections,Dialogs,State,ViewModel}.kt` and services into engine/receiver/notification helpers.
7. **Canonical `ui/theme/` & `ui/components/`:** Keep `Color.kt`, `Fonts.kt`, `Motion.kt`, `Shapes.kt`, `Spacing.kt`, `Type.kt`, `Theme.kt` separate and identical in structure across all apps.
8. **Compose & Comments:** Use `@Immutable` state, `collectAsStateWithLifecycle()`, `key` + `contentType` in lazy lists, `LocalReducedMotion`, and `WindowInsets.safeDrawing` once at root `Scaffold`. Add concise KDoc on public components/states/workarounds; inline comments explain *why*, never *what*.
9. **Adaptive Icons:** Always ship 3-layer `VectorDrawable` icons (`background`, `foreground`, API 33+ `evenOdd` `monochrome`) — never raster PNG mipmaps. *(Current launcher mipmaps are still PNG pending a vector brand mark.)*
10. **Verify Before Done:** Run `./gradlew testDebugUnitTest assembleDebug` (or `./gradlew assembleDebug` when no unit tests exist) and visually check Light, Dark, AMOLED, `200%` font scale, RTL, and bottom-scroll clearance.

### Project-Specific Guardrails
- Keep GPLv3 license headers on edited and new Kotlin files. **Never copy GPLv3+ code into MIT `zax4r0-suite`.**
- If distributing modified builds publicly, follow GPLv3 Section 7 terms in `LICENSE` (rename/package ID change, fork disclosure, About-screen attribution).
- Do not modify the call recording engine, hidden API stubs (`android-framework-hidden-stubs`), or CI signing configuration during UI refactors.
- Keep `app/src/main/assets/scrcpy-server` (**`5.0`**, Gradle APK bundle) separate from `ScrcpyDroid`'s patched `3.1` jar.

## Privilege Stack (Pure Porter SDK — No Legacy Shizuku)
- Legacy `dev.rikka.shizuku:api` & `provider` are **removed**. This app uses **`com.github.d4rken-org.porter-api:sdk-extras:0.9.1`** exclusively.
- `AndroidManifest.xml` declares `eu.zax4r0.porter.permission.API`, `eu.darken.porter.permission.API`, and `ShizuPorterApiProvider` (removing default `PorterApiProvider` via `tools:node="remove"`).
- `ShizukuConnectionManager.kt` binds `ShellService` natively via `PorterConnection.userService(UserServiceArgs(...))`. `AppNavigationScreen.kt` collects `Porter.state` + `connection.permission` reactively so onboarding updates immediately.
- **No-root ADB note:** Without root, at least one of USB Debugging (`adb_enabled`) or Wireless Debugging (`adb_wifi_enabled`) must stay ON so `adbd`'s cgroup keeps Porter alive.

## `zax4r0-suite` & Hand-in-Hand Integration
- **Shared library:** `dev.zax4r0.suite:suite-ipc:1.0.0` (MIT repo [`zax4r0/zax4r0-suite`](https://github.com/zax4r0/zax4r0-suite), published to `mavenLocal()` and JitPack `v1.0.0`).
- **Security model:** Explicit package-targeted broadcasts gated by `dev.zax4r0.suite.permission.IPC` (`protectionLevel="signature"`), sharing the global debug+release key (`~/.gradle/init.d/zax4r0-release-signing.gradle`).
- **This app's role (Producer):**
  - `RecordingForegroundService.kt` acquires `HoldFlags.CALL_RECORDING` (`holdId = "active-call"`) after entering `RecordingServiceState.Active`, renews its TTL every `RECOMMENDED_RENEW_INTERVAL_MS` (4 min), and releases it idempotently in `stopRecordingSessionAndService()` and `onDestroy()`.
  - `RecordingServiceLifecycleHelper.kt` emits `RECORDING_FINISHED` with the verified recording URI (outside the notification toggle check) so `SwiftFTPS` can react/back up recordings.
- **Toolchain & device notes:** Baseline: Gradle `9.9.3`, AGP `9.4.1`, Kotlin `2.4.21` (built-in), `compileSdk 37`, `compose-bom 2026.09.00`, `material3 1.5.0`. Always install on `--user 0` (never Private Space `user 10`).
