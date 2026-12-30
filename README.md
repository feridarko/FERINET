# FERINET Android VPN

FERINET is being rebuilt on the **v2rayNG Android client and Xray engine** rather than using a placeholder VPN service.

## Build

GitHub Actions checks out the v2rayNG source at the pinned upstream revision
[`49a17b3da81381fd7e22a23617f71a6bb4988831`](https://github.com/2dust/v2rayNG/commit/49a17b3da81381fd7e22a23617f71a6bb4988831),
including its recursive submodules, builds the native hev TUN bridge, downloads
the matching AndroidLibXrayLite AAR, applies the FERINET app label, and builds
the Android APK.

Run the **Build FERINET Android VPN** workflow from the Actions tab or push to
`main`. The resulting APK is uploaded as the `FERINET-Android-debug` artifact.

## Included upstream components and licenses

- [v2rayNG](https://github.com/2dust/v2rayNG) — GPL-3.0
- [AndroidLibXrayLite](https://github.com/2dust/AndroidLibXrayLite) — see its repository license
- [hev-socks5-tunnel](https://github.com/heiher/hev-socks5-tunnel) — see its repository license

The build uses upstream code and native components; the corresponding source
and license notices are available from the linked repositories at the pinned
revision. FERINET changes in this repository are distributed under GPL-3.0
where they form part of the combined work. See `LICENSES/v2rayNG-GPL-3.0.txt`.

## Important

The workflow build is an upstream-based functional VPN client with FERINET
branding. It is not yet a full migration of every FERINET-specific screen or
feature. Do not publish binaries without preserving the applicable license
notices and corresponding-source availability.


## Independent WireGuard / AmneziaWG quick connect

The Android build includes the embeddable AmneziaWG tunnel engine
(`com.zaneschepke:amneziawg-android:2.3.7`, Apache-2.0) alongside the
existing Xray engine. The FERINET dashboard has a separate quick-connect action. It fetches
community-maintained public configuration lists, parses WireGuard URI
entries, tries candidates one at a time, and accepts a candidate only after
both a real WireGuard handshake and an HTTPS connectivity probe (HTTP 204).
It monitors the active tunnel and rotates through the entire candidate pool automatically if
the connection stops responding, including wrapping from the last candidate back to the first.
Connectivity verification uses multiple independent HTTPS 204 endpoints so one blocked probe
provider does not by itself mark a working tunnel as failed.

Only one Android VPN interface can be active at a time. Starting AmneziaWG
therefore stops the active Xray service first; choosing Xray from the main
button stops AmneziaWG before starting Xray.

Public configurations are supplied by third parties and may be unreliable
or untrusted. FERINET does not operate those servers or guarantee privacy,
uptime, or free access. Users are shown a warning before the first connection. Android's VPN permission
is requested on first use when it has not already been granted.
