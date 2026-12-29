"""Prueft die Auswertung an einer echten Aufnahme vom V-W2."""
import json
from pathlib import Path

from custom_components.ruder_app.parser import parse_rower_data

FRAMES = [
    parse_rower_data(bytes.fromhex(f["hex"]))
    for f in json.loads((Path(__file__).parent / "daten/aufnahme_2026-12-29.json").read_text())
    if f["uuid"] == "2ad1"
]


def test_letzter_stand_vor_der_abschaltung():
    assert max(f["distance"] for f in FRAMES) == 84
    assert max(f["stroke_count"] for f in FRAMES) == 14


def test_monitor_rechnet_sechs_meter_pro_schlag():
    assert {f["distance"] / f["stroke_count"] for f in FRAMES if f["stroke_count"]} == {6}


def test_watt_haengen_nur_an_der_schlagzahl():
    ratio = [f["power"] / f["stroke_rate"] for f in FRAMES if f["stroke_rate"]]
    assert max(ratio) - min(ratio) < 0.05
