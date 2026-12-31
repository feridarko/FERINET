#!/usr/bin/env python3
"""Apply FERINET's fixed purple/white visual identity to the pinned Hiddify Next checkout."""
from pathlib import Path

def replace(path, old, new, count=None):
    p = Path(path)
    s = p.read_text(encoding="utf-8")
    n = s.count(old)
    if n == 0:
        raise SystemExit(f"Branding patch anchor not found in {path}: {old!r}")
    if count is not None and n != count:
        raise SystemExit(f"Expected {count} occurrence(s) in {path}, found {n}")
    p.write_text(s.replace(old, new), encoding="utf-8")

replace(
    "lib/core/theme/app_theme.dart",
    "ColorScheme.fromSeed(seedColor: const Color(0xFF293CA0))",
    "ColorScheme.fromSeed(seedColor: const Color(0xFF7651D5))",
    1,
)
replace(
    "lib/core/theme/app_theme.dart",
    "ColorScheme.fromSeed(seedColor: const Color(0xFF293CA0), brightness: Brightness.dark)",
    "ColorScheme.fromSeed(seedColor: const Color(0xFF7651D5), brightness: Brightness.dark)",
    1,
)
replace(
    "lib/core/theme/theme_extensions.dart",
    "idleColor: Color(0xFF4a4d8b),",
    "idleColor: Color(0xFF7651D5),",
    1,
)
replace(
    "lib/core/theme/theme_extensions.dart",
    "connectedColor: Color(0xFF44a334),",
    "connectedColor: Color(0xFF35A66B),",
    1,
)
replace(
    "lib/features/home/widget/connection_button.dart",
    "const Color(0xFF455FE9)",
    "const Color(0xFF7651D5)",
)
replace(
    "android/app/src/main/AndroidManifest.xml",
    'android:label="Hiddify"',
    'android:label="FERINET"',
)

# On phones, keep profile management as a first-class bottom-navigation destination.
# The upstream mobile shell previously exposed only Home and Settings.
replace(
    "lib/core/router/go_router/routing_config_notifier.dart",
    """String getNameOfBranch(bool isMobileBreakpoint, bool showProfilesAction, int index) => isMobileBreakpoint
    ? ['home', 'settings'][index]
    : ['home', if (showProfilesAction) 'profiles', 'connections', 'settings', 'logs', 'about'][index];

int getIndexOfBranch(bool isMobileBreakpoint, bool showProfilesAction, String name) => isMobileBreakpoint
    ? ['home', 'settings'].indexOf(name)
    : ['home', if (showProfilesAction) 'profiles', 'connections', 'settings', 'logs', 'about'].indexOf(name);""",
    """String getNameOfBranch(bool isMobileBreakpoint, bool showProfilesAction, int index) =>
    isMobileBreakpoint
    ? ['home', if (showProfilesAction) 'profiles', 'settings'][index]
    : ['home', if (showProfilesAction) 'profiles', 'connections', 'settings', 'logs', 'about'][index];

int getIndexOfBranch(bool isMobileBreakpoint, bool showProfilesAction, String name) =>
    isMobileBreakpoint
    ? ['home', if (showProfilesAction) 'profiles', 'settings'].indexOf(name)
    : ['home', if (showProfilesAction) 'profiles', 'connections', 'settings', 'logs', 'about'].indexOf(name);""",
    1,
)
replace(
    "lib/core/router/go_router/routing_config_notifier.dart",
    """    if (isMobileBreakpoint == true) {
      showProfilesAction = false;
    } else {
      final hasAnyProfile = ref.watch(hasAnyProfileProvider);
      // The first routes wait until it is known which they are. Later ones do not: the loading page would
      // take the place of the shell and close every dialog
      if (!_routesMade && !hasAnyProfile.hasValue && !hasAnyProfile.hasError) return loadingConfig;
      showProfilesAction = hasAnyProfile.value ?? false;
    }""",
    """    final hasAnyProfile = ref.watch(hasAnyProfileProvider);
    // The first routes wait until it is known whether profiles exist. Later ones do not:
    // the loading page would take the place of the shell and close every dialog.
    if (!_routesMade && !hasAnyProfile.hasValue && !hasAnyProfile.hasError) return loadingConfig;
    showProfilesAction = hasAnyProfile.value ?? false;""",
    1,
)
replace(
    "lib/core/router/adaptive_layout/my_adaptive_layout.dart",
    "selectedIndex: navigationShell.currentIndex <= 1 ? navigationShell.currentIndex : 0,",
    "selectedIndex: navigationShell.currentIndex,",
    1,
)
replace(
    "lib/core/router/adaptive_layout/my_adaptive_layout.dart",
    "if (showProfilesAction && !isMobileBreakpoint) ShellRouteAction(Icons.view_list_rounded, t.pages.profiles.title),",
    "if (showProfilesAction) ShellRouteAction(Icons.view_list_rounded, t.pages.profiles.title),",
    1,
)
print("FERINET mobile profile navigation applied.")

print("FERINET purple theme, branding, and mobile profile navigation applied.")
