// WLAN: Einrichtung über ein eigenes, verschlüsseltes Netz, danach Live-Seite im Heimnetz.
#include "netz.h"
#include <DNSServer.h>
#include <ESPmDNS.h>
#include <Preferences.h>
#include <Update.h>
#include <WebServer.h>
#include <LittleFS.h>
#include <WiFi.h>
#include <lwip/sockets.h>
#include <mbedtls/sha256.h>
#include "geheim.h"

static const char *NAME = "ruder-sensor";
static WebServer server(80);
static DNSServer dns;
static WiFiServer strom(3333);
static WiFiClient hoerer[3];
static Preferences ablage;
static String ssid[2], passwort[2], auswahl;
static int dran = 0;  // zuletzt versuchtes Netz
static uint32_t ohneNetzMs = 0;
static int versuche = 0;
static volatile int trennungen = 0, trennGrund = 0;
static bool einrichtung = false, verbunden = false, updateErlaubt = false;
static uint32_t versuchMs = 0, verbundenMs = 0;

static const char KOPF[] = "<!doctype html><html lang=de><meta charset=utf-8><meta name=viewport content='width=device-width'>"
  "<title>Ruder-Sensor</title><style>body{font:18px sans-serif;background:#0d1a22;color:#eee;margin:24px;max-width:600px}"
  "input,button{font:inherit;width:100%;padding:12px;margin:8px 0;box-sizing:border-box}b{font-size:44px}"
  ".k{background:#18303d;padding:16px;border-radius:12px;margin:12px 0}a{color:#7cd}</style>";

static const char SEITE[] = "<h2>Ruder-Sensor</h2><div id=a>Lade…</div><p id=n></p><p><a href=/daten.csv>Aufzeichnung laden</a></p><script>"
  "let v=[];async function f(){try{let s=await(await fetch('/status',{signal:AbortSignal.timeout(3000)})).json(),t=s.ms;"
  "if(v.length&&t<v[0].ms)v=[];v.push(s);while(v.length>1&&t-v[1].ms>=10000)v.shift();"
  "a.innerHTML=s.kanal.map((k,i)=>k.modus=='aus'?'':`<div class=k>Eingang ${k.pin}: ${k.pegel?'offen':'geschlossen'}<br><b>${k.flanken}</b> Wechsel, `+"
  "`${k.flanken-v[0].kanal[i].flanken} in den letzten 10 Sekunden</div>`).join('')||'Alle Eingänge sind aus.';"
  "n.textContent=`Empfang ${s.rssi} dBm, verpasst ${s.verpasst}, läuft seit ${Math.floor(t/60000)} Minuten`+(s.speicher?'':', SPEICHERFEHLER')}"
  "catch(e){n.textContent='Keine Verbindung zum Sensor'}setTimeout(f,500)}f()</script>";

static String sicher(String s) {
  s.replace("&", "&amp;"); s.replace("<", "&lt;"); s.replace(">", "&gt;");
  s.replace("'", "&#39;"); s.replace("\"", "&quot;");
  return s;
}

static bool uebersEinrichtungsnetz() { return einrichtung && server.client().localIP() == WiFi.softAPIP(); }

static bool verwalter() {
  if (server.authenticate("admin", VERWALTER_PASSWORT)) return true;
  server.requestAuthentication();
  return false;
}

static void startseite() {
  if (!uebersEinrichtungsnetz()) return server.send(200, "text/html", String(KOPF) + SEITE);
  String h = KOPF;
  if (verbunden) h += "<h2>Verbunden</h2><p>Der Sensor ist jetzt im Heimnetz. Verbinde dein Handy wieder mit deinem normalen WLAN und öffne dort:</p><p><b style='font-size:26px'>http://" + WiFi.localIP().toString() + "</b></p>";
  else {
    h += "<h2>WLAN einrichten</h2>";
    if (ssid[0].length() || ssid[1].length()) h += "<p>Noch keine Verbindung. Entweder warten und neu laden oder die Angaben prüfen.</p>";
    h += "<p>Ein Netz genügt. Ein leeres Passwort lässt das gespeicherte unverändert.</p><form method=post action=/wlan>";
    for (int i = 0; i < 2; i++) {
      String n = ssid[i].length() ? ssid[i] : String(i ? NETZ_2 : NETZ_1);
      h += "<div class=k><label>WLAN " + String(i + 1) + "<input name=s" + i + " list=l maxlength=32 autocapitalize=off autocomplete=off value='" + sicher(n) +
           "'></label><label>Passwort<input name=p" + i + " type=password maxlength=63></label></div>";
    }
    h += "<datalist id=l>" + auswahl + "</datalist><button>Verbinden</button></form>";
  }
  server.send(200, "text/html", h);
}

static void verbinde() {
  versuchMs = millis();
  // Jedes Netz zweimal versuchen: Nach einem Neustart lehnt der Router den ersten Versuch manchmal ab.
  if (versuche++ % 2 == 0 && ssid[1 - dran].length()) dran = 1 - dran;
  if (!ssid[dran].length()) return;
  WiFi.disconnect();
  WiFi.begin(ssid[dran].c_str(), passwort[dran].c_str());
}

static void wlanSpeichern() {
  if (!uebersEinrichtungsnetz()) return server.send(403, "text/plain", "Nur im Einrichtungsnetz");
  for (int i = 0; i < 2; i++) {
    String n = server.arg("s" + String(i)), p = server.arg("p" + String(i));
    if (n == ssid[i] && !p.length()) continue;
    if (!p.length()) n = "";  // ohne Passwort nicht versuchen, offene Netze sind nicht vorgesehen
    ssid[i] = n;
    passwort[i] = p;
    ablage.putString(i ? "ssid1" : "ssid0", n);
    ablage.putString(i ? "pass1" : "pass0", p);
  }
  dran = 1;
  versuche = 0;
  server.send(200, "text/html", String(KOPF) + "<meta http-equiv=refresh content='25;url=/'><h2>Ich verbinde…</h2><p>Bitte etwa 30 Sekunden warten. Trennt sich das Handy, verbinde es noch einmal mit „Ruder-Sensor“ und öffne http://192.168.4.1</p>");
  delay(300);
  verbinde();
}

static void daten() {
  server.setContentLength(CONTENT_LENGTH_UNKNOWN);
  server.sendHeader("Content-Disposition", "attachment; filename=flanken.csv");
  server.send(200, "text/csv", "aufnahme,zeit_us,kanal,pegel\n");
  static String block;
  block = "";
  alleFlanken([](const char *z) {
    block += z;
    block += '\n';
    if (block.length() > 1300) { server.sendContent(block); block = ""; }
  });
  server.sendContent(block + "ende\n");
  server.sendContent("");
}

static void updateTeil() {
  HTTPUpload &u = server.upload();
  if (u.status == UPLOAD_FILE_START) {
    updateErlaubt = server.authenticate("admin", VERWALTER_PASSWORT);
    if (updateErlaubt) Update.begin();
  } else if (!updateErlaubt) return;
  else if (u.status == UPLOAD_FILE_WRITE) Update.write(u.buf, u.currentSize);
  else if (u.status == UPLOAD_FILE_END) updateErlaubt = Update.end(true);
  else if (u.status == UPLOAD_FILE_ABORTED) { Update.abort(); updateErlaubt = false; }
}

static void updateFertig() {
  if (!verwalter()) return;
  bool ok = updateErlaubt && !Update.hasError();
  updateErlaubt = false;
  server.send(ok ? 200 : 500, "text/plain", ok ? "ok, Neustart\n" : String("Fehler: ") + Update.errorString() + "\n");
  if (ok) { delay(500); WiFi.disconnect(); delay(200); ESP.restart(); }
}

// Kanal für neue Versionen der Tablet-App: /app.txt beschreibt /app.apk.
// Android nimmt nur eine APK an, die mit demselben Schlüssel signiert ist wie die installierte App.
static File appDatei;
static mbedtls_sha256_context appSumme;
static bool appOk = false;

static void appTeil() {
  HTTPUpload &u = server.upload();
  if (u.status == UPLOAD_FILE_START) {
    appOk = server.authenticate("admin", VERWALTER_PASSWORT);
    if (!appOk) return;
    // Beide Versionen passen nicht zugleich in den Speicher. Ohne app.txt bietet die App nichts an.
    LittleFS.remove("/app.txt");
    LittleFS.remove("/app.apk");
    appDatei = LittleFS.open("/app.apk", "w");
    appOk = appDatei;
    mbedtls_sha256_init(&appSumme);
    mbedtls_sha256_starts(&appSumme, 0);
  } else if (!appOk) return;
  else if (u.status == UPLOAD_FILE_WRITE) {
    appOk = appDatei.write(u.buf, u.currentSize) == u.currentSize;
    mbedtls_sha256_update(&appSumme, u.buf, u.currentSize);
  } else if (u.status == UPLOAD_FILE_END) appDatei.close();
  else { appDatei.close(); appOk = false; }
}

static void appFertig() {
  if (!verwalter()) return;
  // stand: mobil-1|Paket|Versionsnummer|Versionsname|Länge|SHA-256 hexadezimal
  String stand = server.arg("stand");
  uint8_t h[32];
  char hex[65];
  if (appOk) mbedtls_sha256_finish(&appSumme, h);
  for (int i = 0; i < 32; i++) snprintf(hex + 2 * i, 3, "%02x", h[i]);
  File f = LittleFS.open("/app.apk", "r");
  bool ok = appOk && f && stand.endsWith("|" + String(f.size()) + "|" + hex);
  f.close();
  appOk = false;
  if (ok) {
    f = LittleFS.open("/app.txt", "w");
    ok = f && f.print(stand) == stand.length();
    f.close();
  }
  if (!ok) { LittleFS.remove("/app.txt"); LittleFS.remove("/app.apk"); }
  server.send(ok ? 200 : 500, "text/plain", ok ? "ok\n" : "Fehler: Prüfsumme, Länge oder Speicherplatz\n");
}

static void sendeDatei(const char *name, const char *art) {
  File f = LittleFS.open(name, "r");
  if (!f) return server.send(404, "text/plain", "Keine App hinterlegt");
  server.streamFile(f, art);
}

static void einrichtungAn() {
  auswahl = "";
  int n = WiFi.scanNetworks();
  for (int i = 0; i < n && i < 20; i++) auswahl += "<option value='" + sicher(WiFi.SSID(i)) + "'>";
  WiFi.scanDelete();
  WiFi.mode(WIFI_AP_STA);
  einrichtung = WiFi.softAP("Ruder-Sensor", EINRICHTUNG_PASSWORT);
  dns.start(53, "*", WiFi.softAPIP());
}

static void einrichtungAus() {
  dns.stop();
  WiFi.softAPdisconnect(true);
  WiFi.mode(WIFI_STA);
  einrichtung = false;
}

void netzStart() {
  ablage.begin("wlan");
  for (int i = 0; i < 2; i++) {
    ssid[i] = ablage.getString(i ? "ssid1" : "ssid0", "");
    passwort[i] = ablage.getString(i ? "pass1" : "pass0", "");
  }
  dran = 1 - ablage.getInt("zuletzt", 0);  // verbinde() wechselt zuerst
  WiFi.onEvent([](arduino_event_id_t, arduino_event_info_t e) {
    trennungen = trennungen + 1;
    trennGrund = e.wifi_sta_disconnected.reason;
  }, ARDUINO_EVENT_WIFI_STA_DISCONNECTED);
  WiFi.persistent(false);
  WiFi.setHostname(NAME);
  WiFi.mode(WIFI_STA);
  WiFi.setSleep(false);
  WiFi.setAutoReconnect(false);  // netzLauf() verbindet selbst, sonst kommen sich beide in die Quere
  server.on("/", HTTP_GET, startseite);
  server.on("/wlan", HTTP_POST, wlanSpeichern);
  server.on("/status", HTTP_GET, [] { server.send(200, "application/json", statusJson()); });
  server.on("/daten.csv", HTTP_GET, daten);
  server.on("/befehl", HTTP_POST, [] { if (verwalter()) server.send(200, "text/plain", befehlMitAntwort(server.arg("b"))); });
  server.on("/update", HTTP_POST, updateFertig, updateTeil);
  server.on("/app", HTTP_POST, appFertig, appTeil);
  server.on("/app.txt", HTTP_GET, [] { sendeDatei("/app.txt", "text/plain"); });
  server.on("/app.apk", HTTP_GET, [] { sendeDatei("/app.apk", "application/vnd.android.package-archive"); });
  server.onNotFound([] {  // Handys öffnen damit die Einrichtung von selbst
    if (!uebersEinrichtungsnetz()) return server.send(404, "text/plain", "Nicht gefunden");
    server.sendHeader("Location", "http://192.168.4.1/");
    server.send(302, "text/plain", "");
  });
  if (ssid[0].length() || ssid[1].length()) verbinde();
  else einrichtungAn();
  server.begin();
  strom.begin();
  strom.setNoDelay(true);
}

void netzLauf() {
  bool jetzt = WiFi.status() == WL_CONNECTED;
  if (jetzt && !verbunden) {
    verbundenMs = millis();
    versuche = 0;
    if (ablage.getInt("zuletzt", 0) != dran) ablage.putInt("zuletzt", dran);
    MDNS.end();
    if (MDNS.begin(NAME)) {
      MDNS.addService("http", "tcp", 80);
      MDNS.addService("rudersensor", "tcp", 3333);
    }
  }
  if (!jetzt && verbunden) {
    ohneNetzMs = millis();
    dran = 1 - dran;  // zuerst dasselbe Netz noch einmal
    verbinde();
  }
  verbunden = jetzt;
  // Nach dem Verbinden bleibt das Einrichtungsnetz noch 2 Minuten, damit die Adresse lesbar ist.
  if (einrichtung && verbunden && millis() - verbundenMs > 120000) einrichtungAus();
  if (!verbunden && (ssid[0].length() || ssid[1].length())) {
    if (!einrichtung && millis() - ohneNetzMs > 60000) einrichtungAn();
    // Beide Netze abwechselnd. Seltener, solange jemand in der Einrichtung ist, das Wechseln stört dort.
    uint32_t pause = einrichtung && WiFi.softAPgetStationNum() ? 40000 : 15000;
    if (millis() - versuchMs > pause) verbinde();
  }
  if (einrichtung) dns.processNextRequest();
  server.handleClient();
  if (WiFiClient neu = strom.accept()) {
    static int naechster = 0;
    int i = 0;
    while (i < 3 && hoerer[i].connected()) i++;
    if (i == 3) i = naechster++ % 3;  // eine alte Verbindung weicht der neuen
    hoerer[i].stop();
    hoerer[i] = neu;
    hoerer[i].setNoDelay(true);
  }
  static uint32_t herzMs = 0;
  if (millis() - herzMs >= 1000) {
    herzMs = millis();
    stromSende("L\n");
  }
}

void stromSende(const String &z) {
  for (WiFiClient &h : hoerer) {
    if (!h.connected()) continue;
    // Nie warten: Ein verschwundenes Tablet darf die Messung nicht aufhalten.
    if (send(h.fd(), z.c_str(), z.length(), MSG_DONTWAIT) != (int)z.length()) h.stop();
  }
}

void netzVergessen() {
  ablage.clear();
  delay(300);
  ESP.restart();
}

String netzJson() {
  return "\"wlan\":{\"nach_start_ms\":" + String(verbundenMs) + ",\"trennungen\":" + String(trennungen) + ",\"grund\":" + String(trennGrund) + "}";
}

String netzText() {
  if (verbunden) return "WLAN verbunden, http://" + WiFi.localIP().toString() + ", " + String(WiFi.RSSI()) + " dBm";
  return einrichtung ? "WLAN-Einrichtung offen: Netz Ruder-Sensor" : "WLAN verbindet";
}
