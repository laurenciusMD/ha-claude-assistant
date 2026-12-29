#pragma once
#include <stdint.h>

// Eine Flanke in 8 Byte: Zeit in Mikrosekunden seit dem Start, Kanal 0 bis 3, neuer Pegel.
constexpr uint64_t NEUSTART = UINT64_MAX;  // Trennmarke, danach zählt die Zeit neu

// Muss auch aus dem Interrupt nutzbar sein, deshalb immer eingebettet.
__attribute__((always_inline)) inline uint64_t packe(uint64_t us, uint8_t kanal, bool pegel) {
  return us << 3 | uint64_t(kanal & 3) << 1 | uint64_t(pegel);
}
inline uint64_t zeit(uint64_t e) { return e >> 3; }
inline uint8_t kanal(uint64_t e) { return e >> 1 & 3; }
inline bool pegel(uint64_t e) { return e & 1; }
