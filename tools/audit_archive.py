"""Verify the optimized bundle contains its own R8 mapping and native symbols if applicable."""
from pathlib import Path
import sys
from zipfile import ZipFile

bundle, mapping = map(Path, sys.argv[1:])
with ZipFile(bundle) as archive:
    names = archive.namelist()
    embedded = archive.read("BUNDLE-METADATA/com.android.tools.build.obfuscation/proguard.map")
    assert embedded == mapping.read_bytes() and embedded, "Missing or mismatched release mapping"
    native = [name for name in names if name.startswith("base/lib/") and name.endswith(".so")]
    symbols = [name for name in names if name.startswith("BUNDLE-METADATA/com.android.tools.build.debugsymbols/")]
    print("Packaged native libraries:", native)
    print("Packaged debug symbols:", symbols)
    for lib in native:
        tail = lib.removeprefix("base/lib/")
        assert any(name.endswith(tail + ".dbg") or name.endswith(tail + ".sym") for name in symbols), lib
