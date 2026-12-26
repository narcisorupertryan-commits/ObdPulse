#!/usr/bin/env python3
"""Build app/src/main/assets/obdex_generic.json from the OBDex generic set (CC0).

Source: https://foerbsnavi.github.io/OBDex/generic.json
The full set is about 37 MB. This script keeps the fields the app uses and clips
long text, so the asset is about 5.7 MB.
"""
import json
import pathlib
import re
import urllib.request

SOURCE = "https://foerbsnavi.github.io/OBDex/generic.json"
OUT = pathlib.Path(__file__).resolve().parent.parent / "app/src/main/assets/obdex_generic.json"


def clip(text, limit):
    text = " ".join(str(text).split())
    if len(text) <= limit:
        return text
    cut = text[:limit]
    m = re.search(r"[.!?](?=[^.!?]*$)", cut)
    if m and m.start() > limit * 0.5:
        return cut[:m.end()]
    sp = cut.rfind(" ")
    return (cut[:sp] if sp > 0 else cut).rstrip(" ,;:") + "..."


def main():
    with urllib.request.urlopen(SOURCE, timeout=120) as response:
        raw = json.load(response)
    out = []
    for x in raw:
        code = str(x.get("code", "")).strip().upper()
        title = (x.get("title") or {}).get("en", "") if isinstance(x.get("title"), dict) else str(x.get("title", ""))
        desc = (x.get("description") or {}).get("en", "") if isinstance(x.get("description"), dict) else str(x.get("description", ""))
        causes = []
        for c in x.get("common_causes") or []:
            lbl = c.get("label") if isinstance(c, dict) else None
            en = lbl.get("en") if isinstance(lbl, dict) else (c if isinstance(c, str) else "")
            if en:
                causes.append(clip(en, 90))
        symptoms = []
        for s in x.get("symptoms") or []:
            en = s.get("en") if isinstance(s, dict) else (s if isinstance(s, str) else "")
            if en:
                symptoms.append(clip(en, 90))
        if not code or not title:
            continue
        out.append({
            "c": code,
            "t": clip(title, 120),
            "k": clip("; ".join(causes[:4]), 260),
            "s": clip("; ".join(symptoms[:3]), 200),
            "d": clip(desc, 300),
        })
    seen = {}
    for e in out:
        seen[e["c"]] = e
    out = list(seen.values())
    OUT.parent.mkdir(parents=True, exist_ok=True)
    with open(OUT, "w", encoding="utf-8") as f:
        json.dump(out, f, ensure_ascii=False, separators=(",", ":"))
    print(len(out), "entries ->", OUT)


if __name__ == "__main__":
    main()
