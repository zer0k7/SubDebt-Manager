import pathlib
import re
import sys
import xml.etree.ElementTree as ET

CATALOG_FILES = [
    pathlib.Path("native/android/app/src/main/java/com/subdebt/nativeapp/brands/BrandCatalog.kt"),
    pathlib.Path("native/android/app/src/main/java/com/subdebt/nativeapp/brands/BankBrandEntries.kt"),
    pathlib.Path("native/android/app/src/main/java/com/subdebt/nativeapp/brands/ServiceBrandEntries.kt"),
]
DRAWABLE_DIR = pathlib.Path("native/android/app/src/main/res/drawable")

def normalize(raw: str) -> str:
    s = raw.lower().replace("+", "+ ")
    s = re.sub(r"[^a-z0-9&+]+", " ", s)
    return re.sub(r"\s+", " ", s).strip()

def main() -> int:
    text = "\n".join(p.read_text(encoding="utf-8") for p in CATALOG_FILES if p.exists())
    entries = []
    blocks = re.findall(r"BrandEntry\((.*?)\n\s*\),?", text, flags=re.DOTALL)
    for block in blocks:
        m = re.match(r'\s*"([^"]+)",\s*BrandRole\.(\w+),\s*"([^"]+)",\s*"([^"]+)"', block)
        if not m:
            continue
        bid, role, name, mono = m.groups()
        al_m = re.search(r"exactAliases\s*=\s*setOf\(([^)]*)\)", block)
        aliases = re.findall(r'"([^"]+)"', al_m.group(1)) if al_m else []
        res_m = re.search(r"drawableRes\s*=\s*R\.drawable\.(\w+)", block)
        status_m = re.search(r"reviewStatus\s*=\s*BrandReviewStatus\.(\w+)", block)
        source_m = re.search(r'sourceRef\s*=\s*"([^"]+)"', block)
        entries.append({
            "id": bid,
            "role": role,
            "name": name,
            "aliases": aliases,
            "drawable": res_m.group(1) if res_m else None,
            "status": status_m.group(1) if status_m else "UNKNOWN",
            "source": source_m.group(1) if source_m else "",
        })

    errors = []
    if not entries:
        errors.append("NO_BRAND_ENTRIES_PARSED")
    seen_ids = set()
    seen_aliases = {}
    for e in entries:
        if e["id"] in seen_ids:
            errors.append(f"DUPLICATE_ID: {e['id']}")
        seen_ids.add(e["id"])
        if not e["source"]:
            errors.append(f"MISSING_PROVENANCE: {e['id']}")
        for a in e["aliases"]:
            na = normalize(a)
            if na in seen_aliases:
                errors.append(f"ALIAS_COLLISION: '{na}' in {seen_aliases[na]} and {e['id']}")
            seen_aliases[na] = e["id"]
        if e["drawable"]:
            xml_path = DRAWABLE_DIR / f"{e['drawable']}.xml"
            if not xml_path.exists():
                errors.append(f"MISSING_DRAWABLE: {xml_path}")
            else:
                raw_xml = xml_path.read_text(encoding="utf-8")
                if "http://" in raw_xml.replace("http://schemas.android.com/apk/res/android", "") or "https://" in raw_xml or "<script" in raw_xml.lower():
                    errors.append(f"UNSAFE_DRAWABLE: {xml_path}")
                ET.parse(xml_path)

    counts = {}
    for e in entries:
        counts[e["status"]] = counts.get(e["status"], 0) + 1
    print(f"BRAND_ENTRIES={len(entries)} STATUS_COUNTS={counts}")
    if errors:
        for err in errors:
            print(err)
        return 1
    print("BRAND_CATALOG_CHECK_PASSED")
    return 0

if __name__ == "__main__":
    sys.exit(main())
