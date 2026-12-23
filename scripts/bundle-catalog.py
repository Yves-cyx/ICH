#!/usr/bin/env python3
"""Regenerate the public Android fallback from a local instance seeded with database/init.sql."""
import argparse
import json
from pathlib import Path
from urllib.request import urlopen

ROOT = Path(__file__).resolve().parents[1]
ASSET = ROOT / "android/app/src/main/assets/heritage-catalog.json"
IMAGES = ROOT / "server/src/main/resources/static"
FIELDS = {"id", "title", "category", "region", "summary", "description", "features",
          "background", "sources", "experiences", "coverUrl", "artKey"}


def validate(items):
    assert len(items) >= 59, "The reference database is incomplete"
    keys = {e["id"] for e in items}
    assert len(keys) == len(items) and min(keys) > 0
    for item in items:
        assert set(item) == FIELDS, "Only the public heritage DTO belongs here"
        assert item["title"] and item["description"] and item["category"]
        assert item["sources"] and all(s["title"] and s["url"].startswith("https://")
                                       for s in item["sources"]), f"Missing source for {item['id']}"
        url = item["coverUrl"]
        if url:
            assert url == f"/images/heritage/heritage-{item['id']:02d}.jpg", url
            assert (IMAGES / url[1:]).is_file(), url
    return sorted(items, key=lambda e: e["id"])


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--port", type=int, default=8096)
    parser.add_argument("--write", action="store_true", help="replace the bundled public catalog")
    parser.add_argument("--offline", action="store_true", help="only check bundled entries and photos")
    args = parser.parse_args()
    if args.offline:
        entries = validate(json.loads(ASSET.read_text(encoding="utf-8")))
    else:
        with urlopen(f"http://127.0.0.1:{args.port}/api/heritage", timeout=8) as response:
            entries = validate(json.load(response)["data"])
        if args.write:
            ASSET.write_text(json.dumps(entries, indent=2, ensure_ascii=False) + "\n",
                             encoding="utf-8", newline="\n")
        else:
            assert entries == json.loads(ASSET.read_text(encoding="utf-8")), "Snapshot differs"
    print(f"OK: {len(entries)} public records, {sum(bool(e['coverUrl']) for e in entries)} photographs.")
