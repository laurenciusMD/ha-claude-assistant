"""Ruder-App: liest das Rudergeraet ueber Bluetooth."""

from __future__ import annotations

from homeassistant.config_entries import ConfigEntry
from homeassistant.const import CONF_ADDRESS, Platform
from homeassistant.core import HomeAssistant

from .client import RowerClient

PLATFORMS = [Platform.SENSOR, Platform.SWITCH]

type RowerConfigEntry = ConfigEntry[RowerClient]


async def async_setup_entry(hass: HomeAssistant, entry: RowerConfigEntry) -> bool:
    entry.runtime_data = RowerClient(hass, entry, entry.data[CONF_ADDRESS])
    await hass.config_entries.async_forward_entry_setups(entry, PLATFORMS)
    return True


async def async_unload_entry(hass: HomeAssistant, entry: RowerConfigEntry) -> bool:
    if ok := await hass.config_entries.async_unload_platforms(entry, PLATFORMS):
        await entry.runtime_data.stop()
    return ok
