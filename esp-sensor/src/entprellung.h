#pragma once
#include <stdint.h>

// Fasst prellende Flanken zu Bündeln zusammen und meldet jedes Schließen des Schalters einmal.
// flanke() läuft im Interrupt, hole() im Hauptprogramm, beide unter derselben Sperre.
struct Entprellung {
  static constexpr uint64_t RUHE_US = 1000;  // gemessenes Prellen: unter 100 us
  static constexpr uint32_t PLATZ = 32;
  struct { uint64_t start; bool pegel; } ring[PLATZ];
  uint64_t letzte = 0;
  uint32_t neu = 0, gelesen = 0;
  bool stabil = true;  // offen

  __attribute__((always_inline)) inline void flanke(uint64_t us, bool pegel) {
    if (neu == 0 || us - letzte >= RUHE_US) ring[neu++ % PLATZ].start = us;
    ring[(neu - 1) % PLATZ].pegel = pegel;
    letzte = us;
  }

  bool hole(uint64_t jetzt, uint64_t &start) {
    if (neu - gelesen > PLATZ) gelesen = neu - PLATZ;
    while (gelesen != neu) {
      if (neu - gelesen == 1 && jetzt - letzte < RUHE_US) return false;  // prellt noch
      auto &b = ring[gelesen++ % PLATZ];
      if (b.pegel == stabil) continue;
      stabil = b.pegel;
      if (!stabil) { start = b.start; return true; }
    }
    return false;
  }
};
