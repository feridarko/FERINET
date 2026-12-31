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
replace(
    "android/app/src/main/AndroidManifest.xml",
    'android:label="Hiddify"',
    'android:label="FERINET"',
)
print("FERINET purple theme and Android labels applied.")
