#!/usr/bin/env python3
"""把 d8 产出的 classes*.dex 与 libs/jni/<abi>/*.so 打进 aapt2 链接出的 APK。"""
import os
import sys
import zipfile


def main() -> int:
    if len(sys.argv) != 4:
        print("usage: pack_apk.py <apk-in> <dex-dir> <apk-out>")
        return 2
    src, dexdir, dst = sys.argv[1:4]
    dex = sorted(f for f in os.listdir(dexdir)
                 if f.startswith("classes") and f.endswith(".dex"))
    if not dex:
        print("no dex in " + dexdir)
        return 1
    jni = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "libs", "jni")
    natives = []
    for abi in sorted(os.listdir(jni)) if os.path.isdir(jni) else []:
        d = os.path.join(jni, abi)
        if not os.path.isdir(d):
            continue
        for so in sorted(os.listdir(d)):
            if so.endswith(".so"):
                natives.append((os.path.join(d, so), "lib/%s/%s" % (abi, so)))
    with zipfile.ZipFile(src, "r") as zin, zipfile.ZipFile(dst, "w", zipfile.ZIP_DEFLATED) as zout:
        for item in zin.infolist():
            if item.filename.startswith("classes") and item.filename.endswith(".dex"):
                continue
            zout.writestr(item, zin.read(item.filename))
        for name in dex:
            zout.write(os.path.join(dexdir, name), name)
        for path, arc in natives:
            zout.write(path, arc)
    print("packed: %s dex, %d so" % (",".join(dex), len(natives)))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
