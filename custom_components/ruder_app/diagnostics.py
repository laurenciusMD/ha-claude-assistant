"""Diagnose: alle mitgeschriebenen Rohdaten zum Herunterladen."""

from __future__ import annotations

from typing import Any

from homeassistant.core import HomeAssistant

from . import RowerConfigEntry


async def async_get_config_entry_diagnostics(
    hass: HomeAssistant, entry: RowerConfigEntry
) -> dict[str, Any]:
    c = entry.runtime_data
    return {
        "status": c.status,
        "verbindungen": c.connections,
        "nachrichten": c.frame_count,
        "lesefehler": c.parse_errors,
        "letzter_fehler": c.last_error,
        "werte": c.values,
        "dienste": c.services,
        "rohdaten": list(c.frames),
    }
