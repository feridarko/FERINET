# FERINET — Hiddify Next Migration

## Goal

Turn FERINET into an independently buildable Android client based on the Hiddify Next application architecture and engines, while retaining a distinct FERINET identity and user interface. This is an application migration, not merely a launcher redesign or a subscription endpoint change.

## Current repository audit (2026-12-31)

- The current Android build checks out a pinned `2dust/v2rayNG` source tree and overlays FERINET launcher code; the current Gradle app is a small Kotlin/Compose wrapper.
- The current application package is `com.ferinet`; the overlay is placed in the v2rayNG Android application package.
- The workflow downloads and inspects a Hiddify sing-ffi Android AAR (currently pinned to Hiddify Core 6.2.1) and imports Hiddify protobuf definitions, but the app is not yet a full Hiddify Next application port.
- The current Hiddify upstream (`hiddify/hiddify-app`) is a Flutter application (Dart 3.10+/Flutter 3.50.3 in its current `main` branch), not a native Kotlin app. Its Android host uses Flutter Gradle integration and its own app bootstrap, feature modules, profile/database layers, and core service integration. A proper migration therefore means adopting the Flutter application source/build system and Android host, not simply swapping the existing AAR.
- The current app also contains FERINET-specific subscription relay and a separate AmneziaWG integration. These need explicit migration decisions rather than being silently discarded.
- The current README itself documents that this is not yet a full migration of every FERINET feature.

## Target architecture

1. **Application foundation:** adopt the Flutter-based Hiddify Next (`hiddify/hiddify-app`) source tree as the application baseline, including its Dart feature architecture, Flutter bootstrap, Android host, and native plugin integration. Keep FERINET-specific code in a clearly separated package/overlay rather than patching upstream files ad hoc.
2. **Core/runtime:** integrate the Hiddify Core / sing-box runtime using the official, version-matched Android bindings and lifecycle APIs. Do not treat downloading an AAR or inspecting its classes as completed runtime integration.
3. **Protocol and profile layer:** retain the upstream profile formats, import/export, subscription parsing and update semantics, proxy groups, routing, DNS, and configuration validation supported by the selected Hiddify release.
4. **VPN lifecycle:** migrate VPN permission, foreground service, TUN setup, network callbacks, traffic monitoring, notifications, and stop/restart handling to the upstream Hiddify Android integration.
5. **Feature parity:** build a release-by-release parity checklist against Hiddify Next Android, including profile management, subscription management, proxy selection, routing, DNS, app proxying, logs/diagnostics, settings, backup/restore, and platform-specific behavior. A feature is not complete until implemented and tested.
6. **FERINET UX:** replace the upstream visual layer with a coherent FERINET design system while preserving accessible navigation and all required controls. Branding must not remove upstream functionality.
7. **Additional engines:** keep AmneziaWG/WireGuard only through a documented engine adapter and a single-VPN ownership coordinator. Avoid concurrent VPN interfaces and ensure reliable engine switching.
8. **Build/release:** pin upstream source revisions and engine versions, preserve license notices and corresponding source obligations, build debug and release variants, and run automated checks before publishing.

## Migration sequence

- [ ] Pin and document the exact Hiddify Next upstream release/commit and inspect its Flutter/Dart, Android host, native core, submodules, licenses, and build requirements.
- [ ] Replace the v2rayNG/Kotlin build with the Hiddify Flutter application build (Flutter SDK, Dart dependencies, code generation, Hiddify Core submodule/artifacts, Android Gradle host).
- [ ] Make a clean upstream Hiddify Android build pass in CI before applying FERINET branding or custom features.
- [ ] Add FERINET application identity, resources, theme, navigation, and design system as a maintainable overlay.
- [ ] Preserve and validate Hiddify's dynamic Free Profiles catalog (WARP & Psiphon, Patterniha, Anonymous, Mahsa, Anonymous Serverless as currently documented), region filtering, consent, retry, and warning flows.
- [ ] Preserve user-created/imported free configurations: automatic WARP registration/profile, `warp://` clipboard import, public subscription/proxy links, and local config imports.
- [ ] Port the FERINET subscription relay integration with safe parsing, error states, refresh behavior, and user controls.
- [ ] Port AmneziaWG/WireGuard through a tested engine coordinator, or explicitly defer it if incompatible with the upstream VPN lifecycle.
- [ ] Complete feature-parity matrix and regression tests on supported Android versions.
- [ ] Produce signed/reproducible release artifacts and publish source/license notices.

## Acceptance criteria

- The Android app is built from the Hiddify Next application source and official compatible core bindings, not from v2rayNG.
- The Hiddify Next Android feature-parity checklist is complete, with any unsupported feature explicitly documented.
- FERINET branding and UI are distinct, but all required functionality remains reachable.
- VPN start/stop, engine switching, subscriptions, imports, routing, DNS, logs, and recovery paths pass tests on physical Android devices.
- CI builds successfully from a clean checkout and artifacts are traceable to pinned source revisions.
- All upstream licenses, notices, and corresponding-source requirements are preserved.

## Free access requirements

See `FERINET_FREE_ACCESS.md` for the detailed scope and test checklist. Hiddify Next upstream already implements a live free-profile catalog and WARP/Psiphon support. The catalog currently documents five profiles, but the list is remote and region-filtered; FERINET must not hard-code the count or claim that all entries are always available. Manual WARP links and ordinary public/personal config imports must remain available alongside the ready-made profiles.

## Important implementation note

This document records the migration target and verified starting state. It does not claim that the migration or feature parity is already implemented. The current Hiddify AAR/protobuf inspection workflow is only groundwork; the next engineering milestone is a clean build of the actual Hiddify Next Android application source.
