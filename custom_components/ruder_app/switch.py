"""Schalter: Verbindung zum Rudergeraet."""

from __future__ import annotations

from typing import Any

from homeassistant.components.switch import SwitchEntity
from homeassistant.core import HomeAssistant
from homeassistant.helpers.entity_platform import AddConfigEntryEntitiesCallback

from . import RowerConfigEntry
from .entity import RowerEntity


async def async_setup_entry(
    hass: HomeAssistant,
    entry: RowerConfigEntry,
    async_add_entities: AddConfigEntryEntitiesCallback,
) -> None:
    async_add_entities([ConnectionSwitch(entry.runtime_data, "verbindung")])


class ConnectionSwitch(RowerEntity, SwitchEntity):
    _attr_name = "Verbindung"
    _attr_icon = "mdi:rowing"

    @property
    def is_on(self) -> bool:
        return self.client.enabled

    async def async_turn_on(self, **kwargs: Any) -> None:
        self.client.start()
        self.async_write_ha_state()

    async def async_turn_off(self, **kwargs: Any) -> None:
        await self.client.stop()
