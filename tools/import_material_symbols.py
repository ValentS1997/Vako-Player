#!/usr/bin/env python3
"""Import selected official Material Symbols Rounded SVGs as Android vectors.

Run deliberately when changing the icon inventory. Upstream is pinned; a missing
asset fails the import instead of silently substituting a different icon family.
"""

from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from urllib.request import urlopen
from xml.etree import ElementTree as ET

UPSTREAM_SHA = "10ecc14790612ca8fd164e3f4ffe9c16fc50d5b7"
ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "app/src/main/res/drawable"
NAMES = (
    "add", "arrow_back", "arrow_forward", "check", "chevron_right", "close",
    "download", "drag_handle", "equalizer", "favorite", "folder",
    "grid_view", "keyboard_arrow_down", "keyboard_arrow_up", "library_music",
    "lock", "lock_open", "more_vert", "music_note", "pause",
    "picture_in_picture_alt", "play_arrow", "queue_music", "refresh",
    "repeat", "repeat_one", "screen_rotation", "search", "settings", "shuffle", "skip_next",
    "skip_previous", "sort", "stop", "timer", "video_library", "view_list",
)


def fetch(name: str) -> tuple[str, str]:
    url = ("https://raw.githubusercontent.com/google/material-design-icons/"
           f"{UPSTREAM_SHA}/symbols/web/{name}/materialsymbolsrounded/{name}_24px.svg")
    root = ET.fromstring(urlopen(url, timeout=20).read())
    view_box = root.attrib["viewBox"].split()
    if view_box != ["0", "-960", "960", "960"]:
        raise ValueError(f"Unexpected viewBox for {name}: {view_box}")
    paths = root.findall("{http://www.w3.org/2000/svg}path")
    if not paths or any("d" not in path.attrib for path in paths):
        raise ValueError(f"Missing path for {name}")
    vector = [
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
        '    android:width="24dp" android:height="24dp"',
        '    android:viewportWidth="960" android:viewportHeight="960">',
        '  <group android:translateY="960">',
    ]
    for path in paths:
        vector.append('    <path android:fillColor="@android:color/white"'
                      f' android:pathData="{path.attrib["d"]}" />')
    vector += ['  </group>', '</vector>', '']
    return name, "\n".join(vector)


def main() -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    with ThreadPoolExecutor(max_workers=8) as pool:
        files = list(pool.map(fetch, NAMES))
    for name, content in files:
        (OUT / f"msr_{name}.xml").write_text(content, encoding="utf-8")
    print(f"Imported {len(files)} rounded vectors from {UPSTREAM_SHA}")


if __name__ == "__main__":
    main()
