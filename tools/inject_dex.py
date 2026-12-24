#!/usr/bin/env python3
"""Replace (or add) classes.dex inside an APK."""
import sys
import zipfile


def main() -> int:
    if len(sys.argv) != 4:
        print("usage: inject_dex.py <apk-in> <classes.dex> <apk-out>")
        return 2
    src, dex, dst = sys.argv[1:4]
    with zipfile.ZipFile(src, "r") as zin, zipfile.ZipFile(dst, "w", zipfile.ZIP_DEFLATED) as zout:
        for item in zin.infolist():
            if item.filename == "classes.dex":
                continue
            zout.writestr(item, zin.read(item.filename))
        zout.write(dex, "classes.dex")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
