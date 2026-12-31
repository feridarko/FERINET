# FERINET free access features

## Scope

FERINET must ship both free-access paths from the Hiddify Next baseline:

1. **Ready-made free profiles**, fetched dynamically from the upstream public catalog.
2. **User-added free configurations**, including the built-in Cloudflare WARP path and manual import of public or personally supplied links/config files.

These features are part of the upstream Flutter app selected as FERINET's base. They must remain reachable in the FERINET-branded build; do not replace them with hard-coded server addresses or a static list.

## 1. Ready-made profiles

The upstream Hiddify app currently publishes these five catalog entries in its free-profile documentation:

- WARP & Psiphon
- Patterniha
- Anonymous
- Mahsa
- Anonymous Serverless

The catalog is fetched at runtime from the upstream `test.configs/free_configs` JSON file, filtered by the selected routing region, and added as ordinary profiles after the user accepts the profile's consent notice. The catalog can change without an app release, and the number shown can vary by region. Do not hard-code "five" in the UI or assume all five are available in every region.

The upstream loader uses GitHub download fallbacks (including jsDelivr and the configured GitHub proxy). Preserve retry/error UI and region filtering.

## 2. User-created / imported free configurations

Keep the upstream add-profile flow available, including:

- Free WARP & Psiphon profile: adds the maintained built-in profile; WARP registers a free Cloudflare device automatically, without requiring the user to own a server or subscription.
- Manual WARP configuration: preserve the upstream `warp://` clipboard/import path and the supported WARP endpoint settings. Do not claim that a WARP account is generated locally by FERINET; registration is performed by the Hiddify Core against Cloudflare.
- Public or personal proxy links: allow adding supported subscription URLs and individual proxy links.
- Local config import: preserve supported text/config files, QR and clipboard flows offered by the upstream add-profile UI.

A "free profile" is not necessarily a user-owned server. Public Mix profiles are operated by third parties, can stop working, and may observe traffic unless the user enables the upstream Extra security option. The app must show consent and safety warnings before adding them.

## 3. FERINET UI requirements

- Keep the add-profile action visible from the home screen.
- Keep the Free section/switch and live catalog in the add-profile sheet.
- Show a loading state, region-specific empty state, retry action, and consent dialog.
- Keep manual/clipboard/file/QR import paths available; do not make a subscription mandatory.
- Localize the experience in Persian and English using the upstream localization system.
- Keep WARP/Psiphon terms consent and Extra security controls intact.

## 4. Verification checklist

- [ ] Build the Hiddify Next Flutter application baseline in FERINET CI.
- [ ] Confirm the Free catalog loads from the live source and filters by selected region.
- [ ] Confirm the five documented entries are displayed where their region rules permit; do not fail if upstream changes the catalog.
- [ ] Add WARP & Psiphon after consent and verify first-run Android VPN permission.
- [ ] Test WARP registration/connectivity and Psiphon TCP-only behavior on a physical Android device.
- [ ] Add one public Mix profile and verify the Extra security choice and warning.
- [ ] Import a user-supplied `warp://` link through the supported clipboard path.
- [ ] Import a normal public subscription link and a local config file.
- [ ] Verify retry/empty/error states when GitHub is unreachable.
- [ ] Confirm no legacy FERINET VPN service competes with the Hiddify VPN service.

## References

- Hiddify free profiles: https://hiddify.com/app/Free-profiles-in-Hiddify-app/
- Hiddify WARP guide: https://hiddify.com/docs/app/How-to-use-WARP-on-Hiddify-App.md
- Hiddify Core WARP: https://hiddify.com/core/features/protocols/warp/
- Hiddify Core Psiphon: https://hiddify.com/core/features/protocols/psiphon/

## Status

This document defines the required implementation and verification for the FERINET port. The upstream code contains these flows, but FERINET's CI build and Android runtime tests have not yet passed; therefore they are not yet certified as working in a FERINET APK.
