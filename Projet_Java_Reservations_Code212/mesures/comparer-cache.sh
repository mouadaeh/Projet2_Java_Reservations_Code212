#!/usr/bin/env bash
# Amélioration mesurée : conserver le cache Maven entre deux builds.
#   comparer-cache.sh [nombre de paires, 3 par défaut]
# Chaque paire lance le même build avec un cache vide, puis avec le cache qu'il a rempli.
set -euo pipefail
cd "$(dirname "$0")/.."
N=${1:-3}
SORTIE=mesures/runs-cache.csv
TEMP=$(mktemp -d)
trap 'rm -rf "$TEMP"' EXIT
CACHE=$TEMP/m2
command -v cygpath >/dev/null && CACHE=$(cygpath -m "$CACHE")

mesurer() { # numéro, état du cache
  local debut fin
  debut=$(date +%s%3N)
  # Tests exclus : le cache Maven n'agit que sur le téléchargement des dépendances et des plugins.
  ./mvnw -B -q clean package -DskipTests "-Dmaven.repo.local=$CACHE" >"$TEMP/journal.txt" 2>&1 \
    || { cat "$TEMP/journal.txt"; exit 1; }
  fin=$(date +%s%3N)
  echo "$1,$2,$((fin - debut)),$(date -u +%Y-%m-%dT%H:%M:%SZ)" | tee -a "$SORTIE"
}

# Télécharge Maven lui-même avant de mesurer.
./mvnw -B -q --version >/dev/null
echo "paire,cache,duree_ms,fin_utc" > "$SORTIE"
for i in $(seq "$N"); do
  rm -rf "$TEMP/m2"
  mesurer "$i" vide
  mesurer "$i" conserve
done

for ETAT in vide conserve; do
  awk -F, -v e="$ETAT" '$2 == e { print $3 }' "$SORTIE" | sort -n | awk -v e="$ETAT" '
    { v[NR] = $1 }
    END { m = NR % 2 ? v[(NR + 1) / 2] : (v[NR / 2] + v[NR / 2 + 1]) / 2
          printf "Cache %-8s : n = %d, médiane %.1f s, min %.1f s, max %.1f s\n", e, NR, m / 1000, v[1] / 1000, v[NR] / 1000 }'
done
