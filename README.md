# FERINET — Hiddify Next based Android client

FERINET is a separately branded Android build based on the upstream [Hiddify Next](https://github.com/hiddify/hiddify-app) Flutter application and its supported Hiddify Core. The legacy v2rayNG/Xray/AmneziaWG implementation has been removed from this branch. The Android package is built from a clean checkout of Hiddify Next; this repository contains only the FERINET branding overlay, build workflow, and migration/verification documentation.

## Build

Open **Actions → Build FERINET on Hiddify Next → Run workflow**.

- Select a pinned Hiddify Next tag or commit for reproducible releases (the default `main` is for development).
- Choose APK or Android App Bundle.
- The workflow checks out Hiddify Next with recursive submodules, applies the FERINET application ID (`com.ferinet`) and visual branding, prepares Hiddify Core, then builds and uploads the artifact.

The workflow has not yet been confirmed successful. Do not treat the app as release-ready until CI passes and real VPN connections are tested on physical Android devices.

## Free access

See [FERINET_FREE_ACCESS.md](FERINET_FREE_ACCESS.md). The target is to preserve Hiddify's live, region-filtered free-profile catalog and user-added free configurations (including WARP and supported manual imports). The catalog is remotely maintained; its entries and count may change. Public third-party configurations are not guaranteed to be safe, private, or online.

## Source and licenses

Hiddify Next and its submodules retain their upstream licenses and notices. FERINET must preserve those notices in distributed builds and provide corresponding source as required by the applicable licenses. This repository does not vendor or duplicate the upstream application source.

## Project status

The current branch is a migration/build foundation, not a verified final release. UI parity with the approved FERINET mockup, app icon/splash, successful APK/AAB build, free-profile validation, and physical-device VPN testing remain release gates. See [HIDDIFY_NEXT_PORT_STATUS.md](HIDDIFY_NEXT_PORT_STATUS.md) and [MIGRATION_HIDDIFY_NEXT.md](MIGRATION_HIDDIFY_NEXT.md).
