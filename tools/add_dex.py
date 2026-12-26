"""Append classes.dex to an aapt2 resources APK, preserving entry compression.
Usage: python add_dex.py <base.apk> <classes.dex> <out.apk>
"""
import sys, zipfile
if len(sys.argv) != 4:
    raise SystemExit("usage: add_dex.py <base.apk> <classes.dex> <out.apk>")
base, dex, out = sys.argv[1:4]
with zipfile.ZipFile(base) as zi:
    names=zi.namelist()
    print("base entries", names)
    assert "classes.dex" not in names
    with zipfile.ZipFile(out,"w") as zo:
        for item in zi.infolist():
            zo.writestr(item, zi.read(item.filename))
        zo.write(dex, "classes.dex", compress_type=zipfile.ZIP_DEFLATED)
print("written", out)
