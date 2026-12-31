# FERINET Hiddify Next port status

## Target

FERINET is intended to be a separately branded Android distribution of the Hiddify Next application, not a wrapper around v2rayNG and not merely an app that downloads Hiddify Core.

The selected upstream is `hiddify/hiddify-app`. It is Flutter/Dart and integrates the Hiddify Core (sing-box based) runtime. The core's supported protocol implementations and configuration features are the engine scope for this port. Do not describe this as including unrelated Xray or other third-party engines unless they are separately integrated and tested.

## Work committed so far

- `MIGRATION_HIDDIFY_NEXT.md`: migration architecture, sequence, and acceptance criteria.
- `.github/workflows/hiddify-next-android.yml`: a manual CI workflow that checks out Hiddify Next (including submodules), installs its pinned Flutter toolchain, prepares its official Android core integration, changes the Android application ID to `com.ferinet` and label to FERINET, and builds APK or AAB artifacts.

## Not yet complete

- The new workflow has not yet been executed; its first run is the build validation milestone.
- Only package identity and launcher label are changed in the bootstrap workflow. A complete FERINET visual redesign, icons, splash screen, colors, navigation polish, and branded assets are not yet implemented.
- FERINET's existing subscription relay and AmneziaWG integration are not yet ported.
- The upstream Hiddify Next feature set is inherited by the new build only after the workflow succeeds; no claim of tested VPN connectivity or full feature parity is made until device tests pass.
- Existing installation upgrade/data migration is not guaranteed. Keeping `com.ferinet` requires a compatible signing key; data schemas and service behavior also need explicit migration testing.

## Engine and VPN validation required

- Verify that the built app starts the Hiddify Core through the upstream Android VPN service integration.
- Test Android VPN permission, TUN establishment, foreground service, connect/disconnect, process death recovery, network changes, and notification behavior.
- Test supported subscription/profile import and update paths and representative protocol configurations supported by the exact pinned core version.
- Confirm that no second VPN service is started concurrently by legacy FERINET components.
- Keep the Hiddify Core version pinned through the upstream `dependencies.properties` and preserve upstream license notices.

## Next steps

1. Run the workflow manually with a pinned Hiddify release/tag (rather than floating `main`) after selecting the release to adopt.
2. Fix any build incompatibilities and record the exact upstream commit/core version.
3. Install and test the resulting APK on physical Android devices.
4. Port FERINET subscription features and design system as separate, reviewable changes.
5. Only then mark the app as a working Hiddify Next-based FERINET release.
