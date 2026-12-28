import pathlib
import re
import sys

INV = pathlib.Path("docs/rewrite/canonical-route-inventory.md")

def main() -> int:
    text = INV.read_text(encoding="utf-8")
    ids = re.findall(r"\|\s*`((?:DST|CMP)-[A-Z0-9-]+)`\s*\|", text)
    paths = re.findall(r"`(native/android/app/src/main/java/[^`]+\.kt)`", text)
    errors = []
    seen = set()
    for i in ids:
        if i in seen:
            errors.append(f"DUPLICATE_ID: {i}")
        seen.add(i)
    for p in paths:
        if not pathlib.Path(p).exists():
            errors.append(f"MISSING_FILE: {p}")
    dst_count = sum(1 for i in ids if i.startswith("DST-"))
    cmp_count = sum(1 for i in ids if i.startswith("CMP-"))
    print(f"ROUTE_INVENTORY_DST={dst_count} CMP={cmp_count} PATHS_VERIFIED={len(paths)}")
    if errors:
        for e in errors:
            print(e)
        return 1
    print("ROUTE_INVENTORY_CHECK_PASSED")
    return 0

if __name__ == "__main__":
    sys.exit(main())
