"""Bluetooth-Verbindung zum Rudergeraet ueber Home Assistant und seine Proxys."""

from __future__ import annotations

import asyncio
from collections import deque
from collections.abc import Callable
import logging
import time
from typing import Any

from bleak.exc import BleakError
from bleak_retry_connector import BleakClientWithServiceCache, establish_connection

from homeassistant.components import bluetooth
from homeassistant.config_entries import ConfigEntry
from homeassistant.core import HomeAssistant, callback

from .const import (
    FTMS_CONTROL_POINT,
    IDLE_SECONDS,
    RAW_FRAMES,
    RETRY_SECONDS,
    ROWER_DATA,
)
from .parser import FrameError, parse_rower_data

_LOGGER = logging.getLogger(__name__)


class RowerClient:
    """Haelt die Verbindung, solange der Schalter an ist. Schreibt nichts ans Geraet."""

    def __init__(self, hass: HomeAssistant, entry: ConfigEntry, address: str) -> None:
        self.hass = hass
        self.entry = entry
        self.address = address
        self.name = entry.title
        self.values: dict[str, float | int | None] = {}
        self.status = "getrennt"
        self.enabled = False
        self.frames: deque[dict[str, Any]] = deque(maxlen=RAW_FRAMES)
        self.services: list[dict[str, Any]] = []
        self.frame_count = 0
        self.parse_errors = 0
        self.connections = 0
        self.last_error: str | None = None
        self._last_activity = 0.0
        self._last_strokes: Any = None
        self._task: asyncio.Task[None] | None = None
        self._listeners: set[Callable[[], None]] = set()

    @property
    def connected(self) -> bool:
        return self.status == "verbunden"

    @callback
    def add_listener(self, listener: Callable[[], None]) -> Callable[[], None]:
        self._listeners.add(listener)
        return lambda: self._listeners.discard(listener)

    @callback
    def _notify(self) -> None:
        for listener in list(self._listeners):
            listener()

    @callback
    def _set_status(self, status: str) -> None:
        self.status = status
        if status != "verbunden":
            self.values = {}
        self._notify()

    @callback
    def start(self) -> None:
        if self._task and not self._task.done():
            return
        self.enabled = True
        self._last_strokes = None
        self._last_activity = time.monotonic()
        self._task = self.entry.async_create_background_task(
            self.hass, self._run(), "ruder_app_verbindung"
        )

    async def stop(self) -> None:
        self.enabled = False
        task, self._task = self._task, None
        if task:
            task.cancel()
            await asyncio.gather(task, return_exceptions=True)
        self._set_status("getrennt")

    def _idle(self) -> bool:
        return time.monotonic() - self._last_activity > IDLE_SECONDS

    async def _run(self) -> None:
        while self.enabled:
            if self._idle():
                _LOGGER.info("Kein Ruderschlag, Verbindung wird getrennt")
                break
            try:
                await self._connect_and_listen()
            except (BleakError, TimeoutError, OSError) as err:
                self.last_error = f"{type(err).__name__}: {err}"
                _LOGGER.warning("Rudergeraet nicht erreichbar: %s", err)
            if self.enabled and not self._idle():
                self._set_status("suche")
                await asyncio.sleep(RETRY_SECONDS)
        self.enabled = False
        self._set_status("getrennt")

    async def _connect_and_listen(self) -> None:
        device = bluetooth.async_ble_device_from_address(
            self.hass, self.address, connectable=True
        )
        if device is None:
            self.last_error = "Kein Signal, Monitor aus oder zu weit weg"
            return
        self._set_status("verbinde")
        lost = asyncio.Event()
        client = await establish_connection(
            BleakClientWithServiceCache,
            device,
            self.name,
            disconnected_callback=lambda _: self.hass.loop.call_soon_threadsafe(lost.set),
            ble_device_callback=lambda: bluetooth.async_ble_device_from_address(
                self.hass, self.address, connectable=True
            )
            or device,
            max_attempts=3,
        )
        try:
            self.connections += 1
            self.services = [
                {
                    "service": s.uuid,
                    "characteristics": [
                        {"uuid": c.uuid, "properties": list(c.properties)}
                        for c in s.characteristics
                    ],
                }
                for s in client.services
            ]
            chars = [
                c
                for s in client.services
                for c in s.characteristics
                if "notify" in c.properties and c.uuid != FTMS_CONTROL_POINT
            ]
            if not any(c.uuid == ROWER_DATA for c in chars):
                self.last_error = "Monitor bietet keine FTMS-Ruderdaten (0x2AD1) an"
                _LOGGER.warning("%s", self.last_error)
            # Ruderdaten zuerst, die uebrigen Kanaele nur zum Mitschreiben.
            for char in sorted(chars, key=lambda c: c.uuid != ROWER_DATA):
                try:
                    await client.start_notify(char, self._handler(char.uuid))
                except BleakError as err:
                    if char.uuid == ROWER_DATA:
                        raise
                    _LOGGER.debug("Kanal %s nicht lesbar: %s", char.uuid, err)
            self._set_status("verbunden")
            while not lost.is_set() and not self._idle():
                try:
                    async with asyncio.timeout(5):
                        await lost.wait()
                except TimeoutError:
                    continue
        finally:
            await client.disconnect()

    def _handler(self, uuid: str) -> Callable[[Any, bytearray], None]:
        @callback
        def received(_char: Any, data: bytearray) -> None:
            self.handle_frame(uuid, bytes(data))

        return received

    @callback
    def handle_frame(self, uuid: str, data: bytes) -> None:
        self.frame_count += 1
        self.frames.append(
            {"t": round(time.time(), 3), "uuid": uuid[4:8], "hex": data.hex()}
        )
        if uuid != ROWER_DATA:
            return
        try:
            # Teilen sich die Werte auf mehrere Nachrichten auf, ergaenzen sie sich.
            self.values.update(parse_rower_data(data))
        except FrameError as err:
            self.parse_errors += 1
            self.last_error = str(err)
            return
        strokes = self.values.get("stroke_count")
        if strokes is not None and strokes != self._last_strokes:
            self._last_strokes = strokes
            self._last_activity = time.monotonic()
        self._notify()
