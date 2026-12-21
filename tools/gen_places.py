#!/usr/bin/env python3
"""Builds app/src/main/assets/places.txt: cities with 15 000+ people from GeoNames (CC BY 4.0, geonames.org),
via the geonamescache package's cities15000.json. Line: name|lat|lon|country. German names for the world-clock
cities of data/Cities.kt where GeoNames knows them as alternate names.
Usage: python3 tools/gen_places.py path/to/cities15000.json"""
import json, re, sys, os
src = sys.argv[1]
d = json.load(open(src, encoding="utf-8"))
kt = open(os.path.join(os.path.dirname(__file__), "..", "app/src/main/java/com/multiapp/data/Cities.kt"), encoding="utf-8").read()
german = set(n.strip() for n in re.findall(r"([^,|\"\n]+)\|[A-Za-z_/]+", kt))
best = {}
for c in d.values():
    for g in german:
        if g == c["name"] or g in c.get("alternatenames", []):
            if g not in best or c["population"] > best[g][1]:
                best[g] = (c["geonameid"], c["population"])
rename = {gid: g for g, (gid, _) in best.items()}
rows = []
for c in sorted(d.values(), key=lambda c: -c["population"]):
    name = rename.get(c["geonameid"], c["name"]).replace("|", " ")
    rows.append(f'{name}|{c["latitude"]:.3f}|{c["longitude"]:.3f}|{c["countrycode"]}')
out = os.path.join(os.path.dirname(__file__), "..", "app/src/main/assets/places.txt")
with open(out, "w", encoding="utf-8") as f:
    f.write("# Orte ab 15 000 Einwohnern, Daten: GeoNames (geonames.org), CC BY 4.0\n")
    f.write("\n".join(rows) + "\n")
print(len(rows), "places,", len(rename), "German names")
