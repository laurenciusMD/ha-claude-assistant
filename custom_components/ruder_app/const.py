"""Konstanten der Ruder-App."""

DOMAIN = "ruder_app"


def _uuid(short: str) -> str:
    return f"0000{short}-0000-1000-8000-00805f9b34fb"


FTMS_SERVICE = _uuid("1826")
ROWER_DATA = _uuid("2ad1")
FTMS_CONTROL_POINT = _uuid("2ad9")

RETRY_SECONDS = 5
# Ohne neuen Ruderschlag wird die Verbindung nach dieser Zeit getrennt,
# damit der Bluetooth-Platz am NSPanel wieder frei ist.
IDLE_SECONDS = 600
RAW_FRAMES = 3000
