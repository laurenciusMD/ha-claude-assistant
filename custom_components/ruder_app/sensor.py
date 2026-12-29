"""Messwerte des Rudergeraets."""

from __future__ import annotations

from homeassistant.components.sensor import (
    SensorDeviceClass,
    SensorEntity,
    SensorEntityDescription,
    SensorStateClass,
)
from homeassistant.const import (
    EntityCategory,
    UnitOfEnergy,
    UnitOfLength,
    UnitOfPower,
    UnitOfTime,
)
from homeassistant.core import HomeAssistant
from homeassistant.helpers.entity_platform import AddConfigEntryEntitiesCallback

from . import RowerConfigEntry
from .client import RowerClient
from .entity import RowerEntity

M = SensorStateClass.MEASUREMENT

SENSORS = (
    SensorEntityDescription(key="stroke_rate", name="Schlagzahl", icon="mdi:rowing",
        native_unit_of_measurement="Schläge/min", state_class=M),
    SensorEntityDescription(key="stroke_count", name="Schläge", icon="mdi:counter"),
    SensorEntityDescription(key="distance", name="Distanz",
        device_class=SensorDeviceClass.DISTANCE,
        native_unit_of_measurement=UnitOfLength.METERS),
    SensorEntityDescription(key="pace", name="Tempo pro 500 m", icon="mdi:speedometer",
        native_unit_of_measurement=UnitOfTime.SECONDS, state_class=M),
    SensorEntityDescription(key="power", name="Leistung (Schätzwert)",
        device_class=SensorDeviceClass.POWER,
        native_unit_of_measurement=UnitOfPower.WATT, state_class=M),
    SensorEntityDescription(key="energy", name="Energie (Schätzwert)",
        device_class=SensorDeviceClass.ENERGY,
        native_unit_of_measurement=UnitOfEnergy.KILO_CALORIE),
    SensorEntityDescription(key="elapsed_time", name="Trainingszeit",
        device_class=SensorDeviceClass.DURATION,
        native_unit_of_measurement=UnitOfTime.SECONDS),
)


async def async_setup_entry(
    hass: HomeAssistant,
    entry: RowerConfigEntry,
    async_add_entities: AddConfigEntryEntitiesCallback,
) -> None:
    client = entry.runtime_data
    async_add_entities([*(RowerSensor(client, d) for d in SENSORS), StatusSensor(client)])


class RowerSensor(RowerEntity, SensorEntity):
    def __init__(self, client: RowerClient, description: SensorEntityDescription) -> None:
        super().__init__(client, description.key)
        self.entity_description = description

    @property
    def available(self) -> bool:
        return self.client.connected

    @property
    def native_value(self) -> float | int | None:
        return self.client.values.get(self.entity_description.key)


class StatusSensor(RowerEntity, SensorEntity):
    _attr_name = "Status"
    _attr_icon = "mdi:bluetooth"
    _attr_entity_category = EntityCategory.DIAGNOSTIC
    _attr_device_class = SensorDeviceClass.ENUM
    _attr_options = ["getrennt", "suche", "verbinde", "verbunden"]
    _unrecorded_attributes = frozenset({"nachrichten", "lesefehler", "letzter_fehler"})

    def __init__(self, client: RowerClient) -> None:
        super().__init__(client, "status")

    @property
    def native_value(self) -> str:
        return self.client.status

    @property
    def extra_state_attributes(self) -> dict[str, object]:
        return {
            "nachrichten": self.client.frame_count,
            "lesefehler": self.client.parse_errors,
            "letzter_fehler": self.client.last_error,
        }
