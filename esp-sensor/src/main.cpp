// Misst nur: zeichnet jede Flanke an bis zu vier Eingängen mit Zeitstempel auf.
// Alle Eingänge sind anfangs aus. Höchstens 3,3 V anlegen.
#include <Arduino.h>
#include <HWCDC.h>
#include <LittleFS.h>
#include <Preferences.h>
#include <WiFi.h>
#include "entprellung.h"
#include "ereignis.h"
#include "netz.h"

constexpr uint8_t PINS[4] = {4, 5, 6, 7};  // frei auf üblichen S3-Boards, keine Start-Pins
constexpr uint32_t PLATZ = 12000;          // 96 KB, der Rest bleibt fürs WLAN
constexpr uint32_t RUHE_MS = 10000;        // Speichern hält Interrupts an, deshalb erst in der Ruhe
constexpr size_t RESERVE = 200 * 1024;
const char *DATEI = "/flanken.bin";

uint64_t *puffer;
volatile uint32_t anzahl = 0, verpasst = 0, letzteMs = 0;
volatile uint32_t zaehler[4];
uint8_t modus[4];  // 0 aus, 1 ohne Widerstand, 2 hoch, 3 runter
const char *MODI[] = {"aus", "ohne", "hoch", "runter"};
portMUX_TYPE sperre = portMUX_INITIALIZER_UNLOCKED;
Preferences merker;
bool speicherOk = false;
volatile bool aufnahmeAn = false;  // jede Flanke mitschreiben, nur zur Fehlersuche: der Speicher reicht für etwa 30 Minuten
Entprellung schalter[4];
String eingabe[2];

String *antwort = nullptr;  // fängt die Ausgabe eines Befehls aus dem WLAN ab

void sende(const String &s) {  // an beide USB-Buchsen
  if (antwort) *antwort += s + "\n";
  Serial0.println(s);
  if (HWCDCSerial.isConnected()) HWCDCSerial.println(s);
}

void IRAM_ATTR flanke(void *arg) {
  uint32_t k = (uint32_t)arg - 1;  // Arduino reicht das Argument 0 nicht weiter, daher 1 bis 4
  uint64_t jetzt = esp_timer_get_time();
  bool p = gpio_get_level((gpio_num_t)PINS[k]);
  portENTER_CRITICAL_ISR(&sperre);
  schalter[k].flanke(jetzt, p);
  if (!aufnahmeAn) {}
  else if (anzahl < PLATZ) { puffer[anzahl] = packe(jetzt, k, p); anzahl = anzahl + 1; }
  else verpasst = verpasst + 1;
  zaehler[k] = zaehler[k] + 1;
  letzteMs = jetzt / 1000;
  portEXIT_CRITICAL_ISR(&sperre);
}

void richteEin(uint8_t k) {
  detachInterrupt(PINS[k]);
  pinMode(PINS[k], modus[k] == 2 ? INPUT_PULLUP : modus[k] == 3 ? INPUT_PULLDOWN : INPUT);
  if (modus[k]) attachInterruptArg(PINS[k], flanke, (void *)(uint32_t)(k + 1), CHANGE);
}

void sichere() {
  uint32_t n = anzahl;
  if (!n || !speicherOk) return;
  if (LittleFS.totalBytes() - LittleFS.usedBytes() < RESERVE) {
    sende("FEHLER: Speicher voll. Erst mit 'ausgeben' abholen, dann 'loeschen'.");
    speicherOk = false;
    return;
  }
  File f = LittleFS.open(DATEI, "a");
  size_t soll = n * sizeof(uint64_t);
  size_t ist = f ? f.write((uint8_t *)puffer, soll) : 0;
  f.close();
  if (ist != soll) {
    sende("FEHLER: Speichern unvollständig");
    speicherOk = false;
    return;
  }
  portENTER_CRITICAL(&sperre);  // Flanken behalten, die inzwischen kamen
  memmove(puffer, puffer + n, (anzahl - n) * sizeof(uint64_t));
  anzahl = anzahl - n;
  portEXIT_CRITICAL(&sperre);
  sende("gespeichert: " + String(n) + " Flanken");
}

void alleFlanken(void (*zeile)(const char *)) {
  int aufnahme = 0;
  char z[64];
  auto eine = [&](uint64_t e) {
    if (e == NEUSTART) { aufnahme++; return; }
    snprintf(z, sizeof z, "%d,%llu,%u,%u", aufnahme, zeit(e), kanal(e) + 1, pegel(e));
    zeile(z);
  };
  File f = LittleFS.open(DATEI, "r");
  static uint64_t block[64];
  size_t n;
  while (f && (n = f.read((uint8_t *)block, sizeof block)) >= sizeof(uint64_t))
    for (size_t i = 0; i < n / sizeof(uint64_t); i++) eine(block[i]);
  // Noch nicht gespeicherte Flanken direkt aus dem Arbeitsspeicher, ohne die Messung anzuhalten.
  for (uint32_t i = 0, m = anzahl; i < m; i++) eine(puffer[i]);
}

void ausgeben() {
  sende("aufnahme,zeit_us,kanal,pegel");
  alleFlanken([](const char *z) { sende(z); });
  sende("ende");
}

String statusJson() {
  String s = "{\"ms\":" + String(millis()) + ",\"rssi\":" + String(WiFi.RSSI()) + ",\"verpasst\":" + String(verpasst) +
             ",\"frei\":" + String(ESP.getFreeHeap()) + ",\"speicher\":" + (speicherOk ? "true" : "false") + ",\"kanal\":[";
  for (int k = 0; k < 4; k++)
    s += String(k ? "," : "") + "{\"pin\":" + PINS[k] + ",\"modus\":\"" + MODI[modus[k]] + "\",\"pegel\":" + digitalRead(PINS[k]) + ",\"flanken\":" + zaehler[k] + "}";
  return s + "]," + netzJson() + "}";
}

void marke() {
  uint64_t m = NEUSTART;
  File f = LittleFS.open(DATEI, "a");
  speicherOk = f && f.write((uint8_t *)&m, sizeof m) == sizeof m;
}

void status() {
  String s = "t=" + String(millis() / 1000) + "s";
  for (int k = 0; k < 4; k++) {
    s += " | " + String(k + 1) + "(GPIO" + String(PINS[k]) + ") " + MODI[modus[k]];
    if (modus[k]) s += " Pegel " + String(digitalRead(PINS[k])) + " Flanken " + String(zaehler[k]);
  }
  s += " | " + netzText() + " | Aufnahme " + (aufnahmeAn ? "an" : "aus");
  sende(s + " | verpasst " + String(verpasst) + (speicherOk ? "" : " | SPEICHERFEHLER"));
}

// Erzeugt über die inneren Widerstände 20 Flanken im Abstand von 5 ms, ohne angeschlossene Adern.
void selbsttest(uint8_t k) {
  if (modus[k]) return sende("Selbsttest nur bei ausgeschaltetem Kanal");
  gpio_num_t pin = (gpio_num_t)PINS[k];
  pinMode(pin, INPUT_PULLDOWN);
  delay(5);
  uint32_t vorher = zaehler[k];
  bool war = aufnahmeAn;
  aufnahmeAn = true;
  attachInterruptArg(pin, flanke, (void *)(uint32_t)(k + 1), CHANGE);
  for (int i = 0; i < 20; i++) {
    gpio_set_pull_mode(pin, i % 2 ? GPIO_PULLDOWN_ONLY : GPIO_PULLUP_ONLY);
    delay(5);
  }
  uint32_t n = zaehler[k] - vorher;
  aufnahmeAn = war;
  richteEin(k);
  sende("Selbsttest Kanal " + String(k + 1) + ": " + String(n) + " von 20 Flanken" + (n == 20 ? " ok" : " FEHLER"));
}

void befehl(String b) {
  b.trim();
  if (b == "ausgeben") return ausgeben();
  if (b == "status") return status();
  if (b == "aufnahme an" || b == "aufnahme aus") {
    aufnahmeAn = b.endsWith("an");
    if (!aufnahmeAn) sichere();
    return status();
  }
  if (b == "wlan vergessen") return netzVergessen();
  if (b == "loeschen") {
    portENTER_CRITICAL(&sperre);
    anzahl = 0;
    portEXIT_CRITICAL(&sperre);
    LittleFS.remove(DATEI);
    marke();
    return sende("Aufnahmen gelöscht");
  }
  int k = b.charAt(0) - '1';
  if (k >= 0 && k < 4 && b.substring(1) == " test") return selbsttest(k);
  for (int m = 0; m < 4; m++)
    if (k >= 0 && k < 4 && b.substring(1) == String(" ") + MODI[m]) {
      modus[k] = m;
      merker.putBytes("modus", modus, 4);
      richteEin(k);
      return status();
    }
  sende("Befehle: status, ausgeben, loeschen, aufnahme an, aufnahme aus, wlan vergessen, '1 hoch', '1 runter', '1 ohne', '1 aus', '1 test' (Kanal 1 bis 4)");
}

String befehlMitAntwort(const String &b) {
  if (b == "ausgeben") return "Dafür /daten.csv nutzen\n";
  String a;
  antwort = &a;
  befehl(b);
  antwort = nullptr;
  return a;
}

void lies(Stream &q, String &zeile) {
  while (q.available()) {
    char c = q.read();
    if (c == '\n' || c == '\r') {
      if (zeile.length()) befehl(zeile);
      zeile = "";
    } else if (zeile.length() < 40) zeile += c;
  }
}

void setup() {
  Serial0.begin(115200);
  HWCDCSerial.begin();
  puffer = (uint64_t *)malloc(PLATZ * sizeof(uint64_t));
  if (!puffer) {
    sende("FEHLER: zu wenig Arbeitsspeicher");
    while (true) delay(1000);
  }
  if (LittleFS.begin(true)) marke();
  merker.begin("rudersensor");
  merker.getBytes("modus", modus, 4);
  for (int k = 0; k < 4; k++) {
    if (modus[k] > 3) modus[k] = 0;
    richteEin(k);
  }
  netzStart();
  sende("Ruder-Sensor bereit");
}

void loop() {
  static uint32_t zuletzt = 0;
  lies(Serial0, eingabe[0]);
  lies(HWCDCSerial, eingabe[1]);
  netzLauf();
  for (int k = 0; k < 4; k++) {
    uint64_t start;
    bool da;
    do {
      portENTER_CRITICAL(&sperre);
      da = schalter[k].hole(esp_timer_get_time(), start);
      portEXIT_CRITICAL(&sperre);
      if (da) stromSende("Z," + String(k + 1) + "," + String(start) + "\n");
    } while (da);
  }
  bool ruhe = (int32_t)(millis() - letzteMs) > (int32_t)RUHE_MS;
  if (anzahl && (ruhe || anzahl > PLATZ * 3 / 4)) sichere();
  if (millis() - zuletzt >= 1000) {
    zuletzt = millis();
    status();
  }
  delay(2);
}
