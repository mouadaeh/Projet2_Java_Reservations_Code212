# Chantier 05 : bloquer une version dégradée

**Mode exécuté :** simulation locale du déploiement progressif, sans cluster. Deux conteneurs avec les mêmes ressources (1 CPU, 256 Mo) reçoivent la même charge. Il n'y a pas de répartition réelle du trafic entre eux.

| Fichier | Rôle |
|---|---|
| `regle.properties` | Métrique, seuil, durée, nombre minimal de requêtes |
| `comparer.sh` | Lance les deux versions, applique la décision, vérifie la version stable |
| `Mesure.java` | Envoie la charge et calcule le p95 |
| `version-ralentie.patch` | Défaut volontaire de V3 : 300 ms ajoutées à `/materiels` |
| `resultats/` | Une mesure par dossier : décision, règle utilisée, toutes les requêtes |

## Règle

Le p95 de `/materiels` doit rester sous 200 ms pendant 60 s, à 10 requêtes par seconde et par version, avec au plus 1 % d'erreurs et au moins 300 requêtes.

| Décision | Condition | Code | Effet |
|---|---|---|---|
| `ACCEPTEE` | Les deux versions respectent la règle | 0 | La candidate reste en service |
| `REJETEE` | Seule la candidate ne respecte pas la règle | 10 | La candidate est arrêtée |
| `PAS DE DECISION` | Trop peu de requêtes, ou version stable hors règle | 20 | La candidate n'est pas promue |

## Mesure officielle

Prérequis : Docker, Git, `curl`, JDK 17+, ports 8091 et 8092 libres. L'image stable est celle du manifeste `deploy/recette/deployment.yaml`.

1. Committer la règle et les scripts. Sinon `comparer.sh` refuse de mesurer.
2. Créer V3 sur une branche de démonstration, jamais fusionnée, depuis la racine du dépôt :

   ```sh
   git switch -c demo/ch05-version-lente
   git apply Projet_Java_Reservations_Code212/deploy/progressif/version-ralentie.patch
   git commit -am "Demo : ralentir /materiels (V3)"
   ```

3. Construire cette branche dans Jenkins et relever le digest de la ligne `Image publiee`.
4. Depuis `Projet_Java_Reservations_Code212`, mesurer :

   ```sh
   bash deploy/progressif/comparer.sh localhost:5000/reservations@sha256:<digest de V3>
   ```

5. Enregistrer le rejet, V3 étant déjà en `DEPLOYING` :

   ```sh
   java -cp target/reservations-1.0.0.jar ma.uca.code212.soumissions.SuiviSoumissions \
     recette reservations-code212 V3 sha256:<digest de V3> echec
   ```

V3 répond toujours à `/health` : la sonde seule ne détecte pas ce défaut, la mesure de latence oui.

## Essai

`ESSAI=1` accepte des images locales et une règle non committée. Le résultat est marqué `ESSAI` et ne sert pas de preuve :

```sh
ESSAI=1 bash deploy/progressif/comparer.sh <image candidate> <image stable>
```

Après une mesure, arrêter les conteneurs : `docker rm -f reservations-stable reservations-candidate`.
