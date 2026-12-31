# FERINET Hiddify Next port status

## Target

FERINET is intended to be a separately branded Android distribution of the Hiddify Next application, not a wrapper around v2rayNG and not merely an app that downloads Hiddify Core.

The selected upstream is `hiddify/hiddify-app`. It is Flutter/Dart and integrates the Hiddify Core (sing-box based) runtime. The core's supported protocol implementations and configuration features are the engine scope for this port. Do not describe this as including unrelated Xray or other third-party engines unless they are separately integrated and tested.

## Work committed so far

- `MIGRATION_HIDDIFY_NEXT.md`: migration architecture, sequence, and acceptance criteria.
- `.github/workflows/hiddify-next-android.yml`: a manual CI workflow that checks out Hiddify Next (including submodules), installs its pinned Flutter toolchain, prepares the official Android core integration, applies FERINET branding, and builds APK or AAB artifacts.
- `.github/scripts/apply_ferinet_branding.py`: a fail-fast build overlay that changes the upstream light/dark theme seed and connection-button palette to FERINET purple, changes Android labels to FERINET, and exposes the existing Profiles page as a mobile bottom-navigation destination when profiles exist.
- The APK and AAB preparation targets are now selected separately, and the workflow checks out the branding overlay independently from the upstream app source.

## Not yet complete

- The new workflow has not yet been executed; its first run is the build validation milestone.
- The current visual patch adds the purple palette, FERINET Android labels, and a mobile Profiles destination (Home / Profiles / Settings when a profile exists). It does not yet reproduce the reference mockup's full home layout, traffic/stat cards, four-item bottom navigation, app icon, or splash screen. Those UI changes remain necessary before the mockup can be called exactly implemented.
- Legacy FERINET v2rayNG/Xray/AmneziaWG application sources, Cloudflare worker, and old Android build files have been removed from this branch. The build workflow compiles the upstream Hiddify Next checkout directly; FERINET-specific legacy engines are intentionally not bundled.
- **Free access scope documented in `FERINET_FREE_ACCESS.md`:** preserve the upstream dynamic free-profile catalog (currently documented as WARP & Psiphon, Patterniha, Anonymous, Mahsa, and Anonymous Serverless; region-filtered and remotely maintained), plus user-added WARP and manual public/personal config import. Upstream Flutter source contains the catalog loader and add-profile UI, but FERINET has not yet passed CI or device tests for these flows.
- The upstream Hiddify Next feature set is inherited by the new build only after the workflow succeeds; no claim of tested VPN connectivity or full feature parity is made until device tests pass.
- Existing installation upgrade/data migration is not guaranteed. Keeping `com.ferinet` requires a compatible signing key; data schemas and service behavior also need explicit migration testing.

## Engine and VPN validation required

- Verify that the built app starts the Hiddify Core through the upstream Android VPN service integration.
- Test Android VPN permission, TUN establishment, foreground service, connect/disconnect, process death recovery, network changes, and notification behavior.
- Test supported subscription/profile import and update paths and representative protocol configurations supported by the exact pinned core version.
- Confirm that only the upstream Hiddify Android VPN service is present and started.
- Keep the Hiddify Core version pinned through the upstream `dependencies.properties` and preserve upstream license notices.

## Next steps

1. Run the workflow manually with a pinned Hiddify release/tag (rather than floating `main`) after selecting the release to adopt.
2. Fix any build incompatibilities and record the exact upstream commit/core version.
3. Install and test the resulting APK on physical Android devices.
4. Implement and visually compare each Flutter page against the approved FERINET mockup, including the home layout, fourth mobile destination, traffic/stat cards, app icon, and splash screen; do not treat palette changes as completion.\n5. Keep the release build upstream-only apart from the FERINET identity and approved UI overlay; do not reintroduce the legacy VPN stack.
6. Validate the free catalog, WARP/Psiphon, manual `warp://` import, public links and local config import on physical devices using `FERINET_FREE_ACCESS.md`.
7. Only then mark the app as a working Hiddify Next-based FERINET release.
