// Spielt eine Aufnahme ab und schreibt die Impulse im Format des Livestroms.
// Aufruf: entprellung_test aufnahme.csv > impulse.txt
#include "../src/entprellung.h"
#include <cstdio>
#include <algorithm>
#include <vector>
int main(int, char **v) {
  FILE *f = fopen(v[1], "r");
  char z[99];
  Entprellung e[2];
  std::vector<std::pair<uint64_t, int>> aus;
  unsigned long long us; int a, k, p, n[2] = {0, 0};
  auto hole = [&](uint64_t jetzt) { for (int i = 0; i < 2; i++) { uint64_t t; while (e[i].hole(jetzt, t)) { aus.push_back({t, i + 1}); n[i]++; } } };
  while (fgets(z, sizeof z, f)) if (sscanf(z, "%d,%llu,%d,%d", &a, &us, &k, &p) == 4) { hole(us); e[k - 1].flanke(us, p); }
  hole(us + 5000);
  std::sort(aus.begin(), aus.end());
  for (auto &x : aus) printf("Z,%d,%llu\n", x.second, (unsigned long long)x.first);
  fprintf(stderr, "entprellung_test: %d und %d Impulse\n", n[0], n[1]);
  return n[0] == 147 && n[1] == 155 ? 0 : 1;  // wie die Auswertung in Python
}
