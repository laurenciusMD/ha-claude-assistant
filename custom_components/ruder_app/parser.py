"""Auswertung der FTMS-Ruderdaten (Characteristic 0x2AD1).

Dieses Modul braucht kein Home Assistant und laesst sich allein testen.
Fehlende Werte bleiben weg, sie werden nie geschaetzt.
"""

from __future__ import annotations


class FrameError(ValueError):
    """Der Datensatz passt nicht zu seinen Flags."""


# Bit, Felder: (Name, Bytes, Vorzeichen, Teiler, Wert fuer "nicht vorhanden")
_FIELDS = (
    (1, (("avg_stroke_rate", 1, False, 2, None),)),
    (2, (("distance", 3, False, 1, None),)),
    (3, (("pace", 2, False, 1, 0xFFFF),)),
    (4, (("avg_pace", 2, False, 1, 0xFFFF),)),
    (5, (("power", 2, True, 1, None),)),
    (6, (("avg_power", 2, True, 1, None),)),
    (7, (("resistance", 2, True, 1, None),)),
    (
        8,
        (
            ("energy", 2, False, 1, 0xFFFF),
            ("energy_per_hour", 2, False, 1, 0xFFFF),
            ("energy_per_minute", 1, False, 1, 0xFF),
        ),
    ),
    (9, (("heart_rate", 1, False, 1, 0),)),
    (10, (("met", 1, False, 10, None),)),
    (11, (("elapsed_time", 2, False, 1, None),)),
    (12, (("remaining_time", 2, False, 1, None),)),
)
_STROKES = (
    ("stroke_rate", 1, False, 2, None),
    ("stroke_count", 2, False, 1, None),
)


def parse_rower_data(data: bytes) -> dict[str, float | int | None]:
    """Einen Datensatz auswerten. Nur enthaltene Felder stehen im Ergebnis."""
    if len(data) < 2:
        raise FrameError("Datensatz kuerzer als zwei Bytes")
    flags = int.from_bytes(data[:2], "little")

    # Bit 0 ist umgekehrt: 0 bedeutet, dass die Schlagdaten enthalten sind.
    fields = [] if flags & 1 else list(_STROKES)
    for bit, group in _FIELDS:
        if flags & (1 << bit):
            fields.extend(group)

    expected = 2 + sum(f[1] for f in fields)
    # FTMS 1.0 sendet den Widerstand mit zwei Bytes, 1.0.1 mit einem.
    if flags & (1 << 7) and len(data) == expected - 1:
        fields = [
            (n, 1, False, d, x) if n == "resistance" else (n, s, g, d, x)
            for n, s, g, d, x in fields
        ]
        expected -= 1
    if len(data) < expected:
        raise FrameError(f"{len(data)} Bytes erhalten, {expected} erwartet")

    result: dict[str, float | int | None] = {}
    pos = 2
    for name, size, signed, divisor, missing in fields:
        raw = int.from_bytes(data[pos : pos + size], "little", signed=signed)
        pos += size
        if raw == missing:
            result[name] = None
        else:
            result[name] = raw / divisor if divisor != 1 else raw
    # Tempo 0 bedeutet Stillstand, nicht unendlich schnell.
    for name in ("pace", "avg_pace"):
        if result.get(name) == 0:
            result[name] = None
    return result
