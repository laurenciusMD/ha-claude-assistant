#pragma once
#include <Arduino.h>
void netzStart();
void netzLauf();
void netzVergessen();
String netzText();
String netzJson();
void stromSende(const String &zeile);  // an alle verbundenen Anzeigen
// Liefert main.cpp:
String statusJson();
String befehlMitAntwort(const String &b);
void alleFlanken(void (*zeile)(const char *));
