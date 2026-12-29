import asyncio
from types import SimpleNamespace as NS
from unittest.mock import AsyncMock, patch

from bleak.exc import BleakError
from homeassistant import config_entries
from homeassistant.helpers import entity_registry as er
from homeassistant.loader import async_get_integration
from pytest_homeassistant_custom_component.common import MockConfigEntry

from custom_components.ruder_app.const import DOMAIN, ROWER_DATA
from custom_components.ruder_app.diagnostics import async_get_config_entry_diagnostics

ADDR = "AA:BB:CC:DD:EE:FF"
FFF1 = "0000fff1-0000-1000-8000-00805f9b34fb"
P = "custom_components.ruder_app.client."
FRAME = bytes.fromhex("2c08") + bytes([48]) + (150).to_bytes(2, "little") + (
    1234).to_bytes(3, "little") + (135).to_bytes(2, "little") + (92).to_bytes(
    2, "little") + (300).to_bytes(2, "little")


class FakeClient:
    def __init__(self):
        self.handlers, self.on_lost = {}, None
        self.services = [NS(uuid="x", characteristics=[
            NS(uuid=FFF1, properties=["notify"]),
            NS(uuid=ROWER_DATA, properties=["notify"])])]
        self.disconnect = AsyncMock()

    async def start_notify(self, char, cb):
        self.handlers[char.uuid] = cb


async def setup(hass):
    entry = MockConfigEntry(domain=DOMAIN, title="ROWER-TEST", unique_id=ADDR, data={"address": ADDR})
    entry.add_to_hass(hass)
    assert await hass.config_entries.async_setup(entry.entry_id)
    await hass.async_block_till_done()
    return entry


def state(hass, platform, key):
    return hass.states.get(er.async_get(hass).async_get_entity_id(platform, DOMAIN, f"{ADDR}_{key}"))


async def switch(hass, on):
    await hass.services.async_call("switch", "turn_on" if on else "turn_off",
        {"entity_id": state(hass, "switch", "verbindung").entity_id}, blocking=True)


async def settle():
    for _ in range(20):
        await asyncio.sleep(0)


async def test_ablauf_mit_abbruch(hass):
    entry = await setup(hass)
    assert state(hass, "sensor", "distance").state == "unavailable"
    clients = []

    async def connect(cls, device, name, disconnected_callback, **kw):
        c = FakeClient()
        c.on_lost = disconnected_callback
        clients.append(c)
        return c

    with patch(P + "bluetooth.async_ble_device_from_address", return_value=NS()), patch(
        P + "establish_connection", side_effect=connect), patch(P + "RETRY_SECONDS", 0):
        await switch(hass, True)
        await settle()
        assert state(hass, "sensor", "status").state == "verbunden"
        assert state(hass, "sensor", "distance").state == "unknown"
        clients[0].handlers[ROWER_DATA](None, bytearray(FRAME))
        clients[0].handlers[FFF1](None, bytearray(b"\x01"))
        assert state(hass, "sensor", "distance").state == "1234"
        assert float(state(hass, "sensor", "stroke_rate").state) == 24
        clients[0].on_lost(None)
        await settle()
        assert len(clients) == 2
        clients[0].disconnect.assert_awaited()
        assert state(hass, "sensor", "distance").state == "unknown"
        await switch(hass, False)
    assert state(hass, "sensor", "status").state == "getrennt"
    clients[1].disconnect.assert_awaited()
    diag = await async_get_config_entry_diagnostics(hass, entry)
    assert [f["uuid"] for f in diag["rohdaten"]] == ["2ad1", "fff1"]
    assert await hass.config_entries.async_unload(entry.entry_id)


async def test_fehler_dann_erneuter_versuch(hass):
    await setup(hass)
    c = FakeClient()
    with patch(P + "bluetooth.async_ble_device_from_address", return_value=NS()), patch(
        P + "establish_connection", side_effect=[BleakError("belegt"), c]), patch(P + "RETRY_SECONDS", 0):
        await switch(hass, True)
        await settle()
        s = state(hass, "sensor", "status")
        assert s.state == "verbunden" and "belegt" in s.attributes["letzter_fehler"]
        await switch(hass, False)


async def test_trennt_bei_leerlauf(hass):
    await setup(hass)
    c = FakeClient()
    with patch(P + "bluetooth.async_ble_device_from_address", return_value=NS()), patch(
        P + "establish_connection", return_value=c), patch(P + "IDLE_SECONDS", -1):
        await switch(hass, True)
        await settle()
    assert state(hass, "switch", "verbindung").state == "off"
    assert state(hass, "sensor", "status").state == "getrennt"


async def test_bluetooth_einrichtung(hass):
    await async_get_integration(hass, DOMAIN)
    info = NS(address=ADDR, name="ROWER-TEST")
    r = await hass.config_entries.flow.async_init(
        DOMAIN, context={"source": config_entries.SOURCE_BLUETOOTH}, data=info)
    assert r["step_id"] == "confirm"
    r = await hass.config_entries.flow.async_configure(r["flow_id"], {})
    assert r["type"] == "create_entry" and r["data"] == {"address": ADDR}
