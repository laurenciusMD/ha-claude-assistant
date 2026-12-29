#include "../src/ereignis.h"
#include <cassert>
#include <cstdio>
#include <initializer_list>
int main() {
  // 5e9 us liegt hinter dem Überlauf eines 32-Bit-Zählers (71 Minuten).
  for (uint64_t us : {0ull, 1ull, 4294967296ull, 5000000000ull, 31536000000000ull})
    for (uint8_t k = 0; k < 4; k++)
      for (bool p : {false, true}) {
        uint64_t e = packe(us, k, p);
        assert(zeit(e) == us && kanal(e) == k && pegel(e) == p && e != NEUSTART);
      }
  puts("ereignis_test: ok");
}
