#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

# Refuser un manifeste non committé
git diff --quiet HEAD -- deployment.yaml || { echo "Manifeste non committé"; exit 1; }

IMAGE=$(grep -oE '[^ "]+@sha256:[0-9a-f]{64}' deployment.yaml) || { echo "Digest invalide"; exit 1; }
REVISION=$(git log -1 --format=%H -- deployment.yaml)

docker pull "$IMAGE"
docker rm -f reservations-recette 2>/dev/null || true
docker run -d --name reservations-recette -p 8088:8080 "$IMAGE"

for _ in {1..30}; do
  if HEALTH=$(curl -fs http://localhost:8088/health); then
    ID=$(docker inspect -f '{{.Image}}' reservations-recette)
    {
      echo "Date     : $(date -Is)"
      echo "Révision : $REVISION"
      echo "Voulu    : $IMAGE"
      echo "Lancé    : $(docker image inspect -f '{{join .RepoDigests " "}}' "$ID")"
      echo "Health   : $HEALTH"
      echo "---"
    } | tee -a releves.txt
    exit 0
  fi
  sleep 2
done
echo "Échec : /health ne répond pas"
docker logs reservations-recette
exit 1