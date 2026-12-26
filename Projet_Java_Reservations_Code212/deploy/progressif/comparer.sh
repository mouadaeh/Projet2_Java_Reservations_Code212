#!/usr/bin/env bash
# Simulation locale d'un déploiement progressif : deux conteneurs, même charge, une règle.
#   comparer.sh <image candidate@sha256:...>             mesure officielle
#   ESSAI=1 comparer.sh <image candidate> [image stable] essai, sans valeur de preuve
# Code de sortie : 0 acceptée, 10 rejetée, 20 pas de décision, 1 panne.
set -euo pipefail
cd "$(dirname "$0")"

CANDIDATE=${1:?Usage : comparer.sh <image candidate@sha256:...>}
MANIFESTE=../recette/deployment.yaml
STABLE=$(grep -oE '[^ "]+@sha256:[0-9a-f]{64}' "$MANIFESTE") || { echo "Digest stable invalide"; exit 1; }

if [ "${ESSAI:-0}" = "1" ]; then
  MODE="ESSAI (sans valeur de preuve)"
  PREFIXE=essai-
  STABLE=${2:-$STABLE}
  REGLE=${REGLE:-regle.properties}
  REVISION="règle non vérifiée dans Git"
else
  MODE="OFFICIEL"
  PREFIXE=
  REGLE=regle.properties
  [ $# -eq 1 ] || { echo "La version stable est celle du manifeste de recette"; exit 1; }
  # La règle doit être fixée avant la mesure, donc déjà committée.
  for FICHIER in "$REGLE" Mesure.java comparer.sh "$MANIFESTE"; do
    git ls-files --error-unmatch "$FICHIER" >/dev/null 2>&1 && git diff --quiet HEAD -- "$FICHIER" \
      || { echo "Refus : $FICHIER n'est pas committé"; exit 1; }
  done
  [[ "$CANDIDATE" =~ @sha256:[0-9a-f]{64}$ ]] || { echo "Refus : la candidate doit être donnée par digest"; exit 1; }
  REVISION=$(git log -1 --format='%H du %cI' -- "$REGLE")
fi

for IMAGE in "$STABLE" "$CANDIDATE"; do
  docker image inspect "$IMAGE" >/dev/null 2>&1 || docker pull "$IMAGE"
done
ID_STABLE=$(docker image inspect -f '{{.Id}}' "$STABLE")
ID_CANDIDATE=$(docker image inspect -f '{{.Id}}' "$CANDIDATE")
[ "$ID_STABLE" != "$ID_CANDIDATE" ] || { echo "Refus : les deux versions sont la même image"; exit 1; }

demarrer() { # nom, port, image : mêmes ressources pour les deux versions
  docker rm -f "$1" >/dev/null 2>&1 || true
  docker run -d --name "$1" --cpus 1 --memory 256m -p "127.0.0.1:$2:8080" "$3" >/dev/null
}
attendre() { # nom, port
  for _ in {1..30}; do
    curl -fs -m 5 "http://127.0.0.1:$2/health" >/dev/null && return 0
    sleep 1
  done
  echo "Panne : $1 ne répond pas sur /health"; docker logs "$1"; return 1
}
demarrer reservations-stable 8091 "$STABLE"
demarrer reservations-candidate 8092 "$CANDIDATE"
attendre reservations-stable 8091
attendre reservations-candidate 8092

DOSSIER=resultats/$PREFIXE$(date -u +%Y%m%dT%H%M%SZ)
mkdir -p "$DOSSIER"
cp "$REGLE" "$DOSSIER/regle.properties"
echo "Mesure en cours ($MODE)..."
CODE=0
java -Dfile.encoding=UTF-8 Mesure.java "$REGLE" http://127.0.0.1:8091 http://127.0.0.1:8092 "$DOSSIER" || CODE=$?
case $CODE in 0|10|20) ;; *) echo "Panne de la mesure (code $CODE)"; exit 1 ;; esac

if [ $CODE -eq 0 ]; then
  ACTION="candidate laissée en service"
elif [ $CODE -eq 10 ]; then
  docker rm -f reservations-candidate >/dev/null
  ACTION="candidate arrêtée"
else
  ACTION="candidate non promue, laissée en place pour une nouvelle mesure"
fi
etat() { curl -fs -m 5 "http://127.0.0.1:$1$2" >/dev/null && echo "répond" || echo "ne répond pas"; }

{
  echo "Date      : $(date -u +%Y-%m-%dT%H:%M:%SZ)"
  echo "Mode      : $MODE, simulation locale sans cluster (deux conteneurs)"
  echo "Règle Git : $REVISION"
  echo "Image stable    : $STABLE"
  echo "Image candidate : $CANDIDATE"
  cat "$DOSSIER/mesures.txt"
  echo "Action    : $ACTION"
  echo "Après     : stable $(etat 8091 /health) sur /health et $(etat 8091 /materiels) sur /materiels ; candidate $(etat 8092 /health)"
} | tee "$DOSSIER/decision.txt"
rm "$DOSSIER/mesures.txt"

# Rejeter la candidate n'a de sens que si l'ancienne version reste accessible.
curl -fs -m 5 http://127.0.0.1:8091/materiels >/dev/null || { echo "Panne : la version stable ne répond plus"; exit 1; }
exit $CODE
