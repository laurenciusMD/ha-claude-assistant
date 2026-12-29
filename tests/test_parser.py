import pytest

from custom_components.ruder_app.parser import FrameError, parse_rower_data


def frame(flags, *parts):
    return flags.to_bytes(2, "little") + b"".join(
        v.to_bytes(n, "little", signed=v < 0) for v, n in parts
    )


def test_typischer_datensatz():
    d = frame(0b100000101100, (48, 1), (150, 2), (1234, 3), (135, 2), (92, 2), (300, 2))
    assert parse_rower_data(d) == {
        "stroke_rate": 24.0, "stroke_count": 150, "distance": 1234,
        "pace": 135, "power": 92, "elapsed_time": 300,
    }


def test_bit0_gesetzt_heisst_keine_schlagdaten():
    assert parse_rower_data(frame(0b101, (500, 3))) == {"distance": 500}


def test_alle_felder():
    d = frame(0x1FFE, (50, 1), (10, 2), (44, 1), (70000, 3), (120, 2), (130, 2), (-5, 2),
              (90, 2), (4, 2), (55, 2), (600, 2), (10, 1), (140, 1), (85, 1), (61, 2), (9, 2))
    r = parse_rower_data(d)
    assert (r["distance"], r["power"], r["resistance"]) == (70000, -5, 4)
    assert (r["energy"], r["heart_rate"], r["met"], r["remaining_time"]) == (55, 140, 8.5, 9)


def test_widerstand_mit_einem_byte():
    r = parse_rower_data(frame(0b100010000001, (7, 1), (61, 2)))
    assert r == {"resistance": 7, "elapsed_time": 61}


def test_fehlende_werte_bleiben_leer():
    r = parse_rower_data(frame(0b1100001001, (0, 2), (0xFFFF, 2), (0xFFFF, 2), (0xFF, 1), (0, 1)))
    assert set(r.values()) == {None}


@pytest.mark.parametrize("d", [b"", b"\x00", b"\x00\x00\x10", b"\x04\x00\x10\x01\x00"])
def test_kaputte_daten(d):
    with pytest.raises(FrameError):
        parse_rower_data(d)
