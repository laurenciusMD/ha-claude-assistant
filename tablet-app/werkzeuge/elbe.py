"""Bereitet die Elbe von Schönebeck bis zur Kanalbrücke Magdeburg für die App auf.

Aufruf: uv run --with shapely python werkzeuge/elbe.py <Ordner für Zwischendaten>
Quelle: OpenStreetMap, © OpenStreetMap-Mitwirkende, Lizenz ODbL 1.0 (openstreetmap.org/copyright).
Ergebnis: app/src/main/assets/elbe.bin und ziele.txt. Orte in Metern, Ursprung ist der Dom,
x nach Osten, y nach Norden. Schon geladene Zwischendaten werden wiederverwendet.
"""

from __future__ import annotations

import json
import math
from pathlib import Path
import random
import struct
import sys
import time
import urllib.parse
import urllib.request

from shapely import STRtree
from shapely.geometry import LineString, Point, Polygon
from shapely.ops import unary_union
from shapely.prepared import prep

ZWISCHEN = Path(sys.argv[1])
ZIEL = Path(__file__).resolve().parent.parent / "app/src/main/assets"
RAHMEN = "51.985,11.58,52.245,11.80"
LAT, LON = 52.1247, 11.6345
KX, KY = 111320 * math.cos(math.radians(LAT)), 111250
FLUSS = (169134581, 30613638, 30613639)  # Elbe, Stromelbe, Elbe in Fließrichtung
SCHRITT, UFER = 20, 24
START, ENDE = (52.0191, 11.7432, -1230), (52.2305, 11.6962, 1250)

# OSM-Nummer, Art des Modells, Name in der App, Höhe in Metern (0 = nicht nötig)
BRUECKEN = (
    (52314928, "seilbruecke", "Elbauenbrücke", 70),
    (24685742, "balken", "Thälmannbrücke", 0),
    (8112584, "bogen", "Sternbrücke", 0),
    (754370256, "hubbruecke", "Hubbrücke", 0),
    (23012121, "balken", "Neue Strombrücke", 0),
    (5169964, "balken", "Jerusalembrücken", 0),
    (5169963, "balken", "", 0),
    (22679011, "fachwerk", "Herrenkrug-Eisenbahnbrücke", 0),
    (146078626, "steg", "Herrenkrugsteg", 0),
    (145557524, "balken", "Autobahnbrücke A 2", 0),
    (469922202, "trog", "Kanalbrücke Magdeburg", 0),
)
ORTE = (
    (93660547, "doppelturm", "St. Jakobi", 45),
    (105852391, "turm", "", 27),
    (270896967, "kirche", "St. Laurentii in Frohse", 32),
    (123154154, "kirche", "", 30),
    (26135898, "faehre", "Gierfähre Westerhüsen", 0),
    (93523583, "kirche", "St. Gertraud in Salbke", 32),
    (271477943, "kirche", "", 35),
    (23639388, "faehre", "Fähre Buckau", 0),
    (30619039, "dampfer", "", 0),
    (661156812, "aussicht", "Albinmüller-Turm", 60),
    (293223049, "felsen", "Domfelsen", 0),
    (22993770, "dom", "Magdeburger Dom", 104),
    (13917808, "doppelturm", "", 50),
    (65172, "zitadelle", "", 30),
    (27745682, "doppelturm", "St. Johannis", 60),
    (176689980, "muehle", "Schiffmühle", 0),
    (32061648, "kirche", "", 40),
    (32061760, "kirche", "", 30),
    (29064020, "kegel", "Jahrtausendturm", 60),
    (33963209, "mast", "", 160),
    (272587056, "kirche", "", 25),
)


def lade(name: str, abfrage: str) -> list[dict]:
    datei = ZWISCHEN / f"{name}.json"
    if not datei.exists():
        daten = urllib.parse.urlencode({"data": f"[out:json][timeout:160];{abfrage}"}).encode()
        kopf = {"User-Agent": "elbe-route-builder/1.0"}
        with urllib.request.urlopen(urllib.request.Request("https://overpass-api.de/api/interpreter", daten, kopf), timeout=180) as a:
            datei.write_bytes(a.read())
        time.sleep(4)
    return json.loads(datei.read_text())["elements"]


def xy(p: dict) -> tuple[float, float]:
    return (p["lon"] - LON) * KX, (p["lat"] - LAT) * KY


def form(e: dict) -> list[tuple[float, float]]:
    return [xy(p) for p in e.get("geometry", [])]


def flaechen(e: dict) -> list[Polygon]:
    ringe = [form(e)] if e["type"] == "way" else [
        [xy(p) for p in m["geometry"]] for m in e.get("members", []) if m.get("role") == "outer" and m.get("geometry")]
    gut = [Polygon(r) for r in ringe if len(r) > 3 and math.dist(r[0], r[-1]) < 1]
    return [p if p.is_valid else p.buffer(0) for p in gut]


def mitte(e: dict) -> Point:
    if "geometry" in e:
        g = form(e)
        return Polygon(g).centroid if len(g) > 3 and g[0] == g[-1] else LineString(g).centroid
    return Point(xy(e.get("center", e)))


def glatt(werte: list[float], n: int) -> list[float]:
    return [sum(t := werte[max(0, i - n) : i + n + 1]) / len(t) for i in range(len(werte))]


def main() -> None:
    zufall = random.Random(5)
    fluss = lade("fluss", f"(way[waterway=river]({RAHMEN});relation[natural=water][water=river]({RAHMEN});"
                 f"way[natural=water][water=river]({RAHMEN}););out geom;")
    wege = {e["id"]: form(e) for e in fluss if e["type"] == "way"}
    linie = LineString([p for i, w in enumerate(FLUSS) for p in (wege[w] if i == 0 else wege[w][1:])])
    s0 = linie.project(Point(xy({"lat": START[0], "lon": START[1]}))) + START[2]
    s1 = linie.project(Point(xy({"lat": ENDE[0], "lon": ENDE[1]}))) + ENDE[2]
    wasser = unary_union([p.buffer(0.5) for e in fluss if e["tags"].get("water") == "river" for p in flaechen(e)
                          if p.distance(linie) < 5])

    def normale(l: LineString, s: float) -> tuple[Point, float, float]:
        a, b = l.interpolate(max(0, s - 15)), l.interpolate(min(l.length, s + 15))
        d = a.distance(b)
        return l.interpolate(s), -(b.y - a.y) / d, (b.x - a.x) / d  # zeigt nach links

    def abstand(l: LineString, s: float, seite: int) -> float:
        p, nx, ny = normale(l, s)
        for d in range(4, 240, 2):
            if not nass.contains(Point(p.x + seite * nx * d, p.y + seite * ny * d)):
                return d
        return 240

    nass = prep(wasser)
    # Das Boot fährt nahe am linken Ufer, dort liegen Schönebeck und Magdeburg.
    stellen = [s0 + i * SCHRITT for i in range(int((s1 - s0) / SCHRITT) + 1)]
    schub = glatt([max(-20, abstand(linie, s, 1) - UFER) for s in stellen], 12)
    punkte = []
    for s, d in zip(stellen, schub):
        p, nx, ny = normale(linie, s)
        punkte.append((p.x + nx * d, p.y + ny * d))
    xs, ys = glatt([p[0] for p in punkte], 5), glatt([p[1] for p in punkte], 5)
    roh = LineString(list(zip(xs, ys)))
    n = int(roh.length / SCHRITT)
    boot = LineString([roh.interpolate(i * SCHRITT) for i in range(n + 1)])
    links = glatt([abstand(boot, i * SCHRITT, 1) for i in range(n + 1)], 1)
    rechts = glatt([abstand(boot, i * SCHRITT, -1) for i in range(n + 1)], 1)

    nah = ",".join("%.5f,%.5f" % (p.y / KY + LAT, p.x / KX + LON) for p in (boot.interpolate(s) for s in range(0, int(boot.length) + 250, 250)))
    haus = lade("haus", f"way[building](around:330,{nah});out geom;")
    land = lade("land", f"(way[natural~'wood|scrub'](around:330,{nah});way[landuse=forest](around:330,{nah});"
                f"relation[landuse=forest](around:330,{nah});relation[natural=wood](around:330,{nah});node[natural=tree](around:200,{nah}););out geom;")
    bruecken = lade("bruecken", f"(way[bridge][highway](around:60,{nah});way[bridge][railway](around:60,{nah});way[man_made=bridge](around:60,{nah}););out geom;")
    orte = lade("orte", f"(nwr[tourism][name]({RAHMEN});nwr[historic][name]({RAHMEN});nwr[building~'church|cathedral'][name]({RAHMEN});"
                f"nwr[amenity=place_of_worship][name]({RAHMEN});way[route=ferry]({RAHMEN});nwr[man_made=tower][name]({RAHMEN}););out tags center;")

    def lage(p: Point) -> tuple[float, float]:
        """Stelle auf der Strecke und Abstand vom Ufer."""
        s = boot.project(p)
        q, nx, ny = normale(boot, s)
        i = min(n, int(s / SCHRITT))
        return s, boot.distance(p) - (links[i] if (p.x - q.x) * nx + (p.y - q.y) * ny > 0 else rechts[i])

    # Häuser
    eigene = {i for i, *_ in ORTE}
    haeuser = []
    for e in haus:
        g = form(e)
        if e["id"] in eigene or len(g) < 4:
            continue
        p = Polygon(g).buffer(0)
        if p.is_empty or p.geom_type != "Polygon" or p.area < 30:
            continue
        s, d = lage(p.centroid)
        t, art = e["tags"], e["tags"].get("building", "yes")
        try:
            h = float(t["height"].split()[0]) if "height" in t else float(t["building:levels"]) * 3.1 + 2 if "building:levels" in t else 0
        except ValueError:
            h = 0
        h = h or {"apartments": 16, "industrial": 9, "garages": 3, "garage": 3, "shed": 3, "roof": 4}.get(art, 7 if p.area < 400 else 10)
        if d < 2 or d > 230 or s <= 0 or s >= boot.length:
            continue
        p = p.simplify(1.0)
        ecken = list(p.exterior.coords)[:-1]
        if len(ecken) > 14:
            ecken = list(p.minimum_rotated_rectangle.exterior.coords)[:-1]
        if not p.exterior.is_ccw:
            ecken.reverse()
        # Kleine Häuser bekommen ein Satteldach, das steht im Modell auf einem Rechteck.
        dach = p.area < 350 and h < 12 and h > 4 and p.area / p.minimum_rotated_rectangle.area > 0.8
        if dach:
            ecken = list(p.minimum_rotated_rectangle.exterior.coords)[:-1]
            if not LineString([*ecken, ecken[0]]).is_ring or Polygon(ecken).exterior.is_ccw is False:
                ecken.reverse()
        haeuser.append((s, 1 if dach else 0, h, ecken))
    haeuser.sort(key=lambda h: h[0])

    # Bebauung je Ufer, 0 bis 100
    dichte = [[0.0] * (n + 1), [0.0] * (n + 1)]
    for s, _, _, ecken in haeuser:
        i = min(n, int(s / SCHRITT))
        q, nx, ny = normale(boot, s)
        seite = 0 if (ecken[0][0] - q.x) * nx + (ecken[0][1] - q.y) * ny > 0 else 1
        dichte[seite][i] += Polygon(ecken).area
    dichte = [[min(100, v / 6) for v in glatt(d, 5)] for d in dichte]

    # Bäume: einzelne aus der Karte, dazu Wald und Gebüsch als Streuung in ihren Flächen
    wald = [p for e in land if e["type"] != "node" and e["tags"].get("natural") != "scrub" for p in flaechen(e)]
    busch = [p for e in land if e["type"] != "node" and e["tags"].get("natural") == "scrub" for p in flaechen(e)]
    grund = STRtree([Polygon(h[3]) for h in haeuser])
    baeume = []
    for e in land:
        if e["type"] == "node":
            p = Point(xy(e))
            s, d = lage(p)
            if 0 < d < 150:
                baeume.append((s, p.x, p.y, 0, zufall.uniform(0.8, 1.2)))
    for liste, art in ((wald, 0), (busch, 1)):
        baum = STRtree(liste)
        for i in range(n):
            for seite, weit in ((1, links), (-1, rechts)):
                for _ in range(22):
                    d = 2 + 140 * zufall.random() ** 1.7
                    s = (i + zufall.random()) * SCHRITT
                    q, nx, ny = normale(boot, s)
                    p = Point(q.x + seite * nx * (weit[i] + d), q.y + seite * ny * (weit[i] + d))
                    if zufall.random() < (0.5 if art == 0 else 0.35) and len(baum.query(p, "within")) and not len(grund.query(p, "within")):
                        baeume.append((s, p.x, p.y, art, zufall.uniform(0.7, 1.35)))
    baeume.sort()

    ziele = []
    osm = {e["id"]: e for e in [*orte, *bruecken, *haus]}
    for nummer, art, name, hoch in BRUECKEN:
        g = LineString(form({e["id"]: e for e in bruecken}[nummer]))
        schnitt = boot.intersection(g)
        s = boot.project(schnitt.centroid if not schnitt.is_empty else boot.interpolate(boot.project(g.centroid)))
        ziele.append((s, 0, 0, art, hoch, name))
    for nummer, art, name, hoch in ORTE:
        p = mitte(osm[nummer])
        ziele.append((boot.project(p), p.x, p.y, art, hoch, name))
    ziele.sort()

    ZIEL.mkdir(parents=True, exist_ok=True)
    with (ZIEL / "elbe.bin").open("wb") as f:
        f.write(struct.pack(">i", n + 1))
        for i, (x, y) in enumerate(boot.coords):
            f.write(struct.pack(">ffffbb", x, y, links[i], rechts[i], int(dichte[0][i]), int(dichte[1][i])))
        f.write(struct.pack(">i", len(baeume)))
        for b in baeume:
            f.write(struct.pack(">fffbf", *b))
        f.write(struct.pack(">i", len(haeuser)))
        for s, art, h, ecken in haeuser:
            f.write(struct.pack(">fbfb", s, art, h, len(ecken)))
            for x, y in ecken:
                f.write(struct.pack(">ff", x, y))
    zeilen = ["# Stelle;x;y;Art;Hoehe;Name - Daten: OpenStreetMap-Mitwirkende, ODbL 1.0"]
    zeilen += [f"{s:.0f};{x:.0f};{y:.0f};{a};{h};{name}" for s, x, y, a, h, name in ziele]
    (ZIEL / "ziele.txt").write_text("\n".join(zeilen) + "\n")
    print(f"{boot.length / 1000:.1f} km, {len(baeume)} Bäume, {len(haeuser)} Häuser, Ufer links {min(links):.0f} bis {max(links):.0f} m, "
          f"rechts {min(rechts):.0f} bis {max(rechts):.0f} m, Datei {(ZIEL / 'elbe.bin').stat().st_size // 1024} KB")
    print("\n".join(zeilen[1:]))


if __name__ == "__main__":
    main()
