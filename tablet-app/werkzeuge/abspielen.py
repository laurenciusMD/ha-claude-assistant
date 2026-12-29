"""Spielt eine ESP-Aufnahme in Echtzeit ab, damit sich die App ohne Rudergerät testen lässt.

Aufruf: python3 abspielen.py ../esp-sensor/test/daten/zehn_zuege_impulse.txt [Port]
App:    adb reverse tcp:3334 tcp:3334
        adb shell am start -S -n io.github.laurenciusmd.ruderapp/.AnzeigeActivity --es sensor 127.0.0.1:3334
"""
import socket
import sys
import time

zeilen = open(sys.argv[1]).read().split()
with socket.create_server(("127.0.0.1", int(sys.argv[2]) if len(sys.argv) > 2 else 3334)) as s:
    leitung, _ = s.accept()
    leitung.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
    leitung.sendall(b"L\n")
    time.sleep(2)
    beginn, erster, herz = time.monotonic(), int(zeilen[0].split(",")[2]), 0
    for z in zeilen:
        while (rest := (int(z.split(",")[2]) - erster) / 1e6 - (time.monotonic() - beginn)) > 0:
            if time.monotonic() - herz > 1:
                herz = time.monotonic()
                leitung.sendall(b"L\n")
            time.sleep(min(rest, 0.2))
        leitung.sendall(z.encode() + b"\n")
    for _ in range(15):
        leitung.sendall(b"L\n")
        time.sleep(1)
