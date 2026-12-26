# Chantier 06 : délai et fréquence de livraison

| Fichier | Contenu |
|---|---|
| `evenements-exemple.csv` | Exemple **reconstitué** : le CSV de l'énoncé n'était pas dans le ZIP reçu. Dates, SHA et digest fictifs |
| `evenements-chantier04.csv` | Événements **réels** de la V2 du chantier 04, sans le build Jenkins |
| `versions.csv` | À remplir : une ligne par version de la campagne finale |
| `ExporterEvenements.java` | Construit le CSV depuis Git, Jenkins et les relevés de recette |
| `CalculerLivraison.java` | Calcule le délai et la fréquence |
| `comparer-cache.sh`, `runs-cache.csv` | Comparaison avec et sans cache Maven |

Prérequis : JDK 17+ et Git. Les commandes se lancent depuis `mesures/`.

## Définitions

- **Délai :** de la date du commit à la première recette réussie de cette version. Une version non livrée n'entre pas dans le calcul.
- **Fréquence :** versions livrées pendant la période, divisées par sa durée en jours. La période est toujours donnée en argument.
- Un redéploiement ou un retour arrière n'est pas une nouvelle livraison.

## Vérifier le calcul sur l'exemple

```sh
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 CalculerLivraison.java evenements-exemple.csv 2026-12-15T00:00:00Z 2026-12-16T00:00:00Z
```

Résultat : 13 min 00 s pour V2, V1 exclue, 1 livraison par jour.

## V2 du chantier 04

```sh
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 CalculerLivraison.java evenements-chantier04.csv 2026-12-26T00:00:00Z 2026-12-27T00:00:00Z
```

Résultat : 6 min 56 s entre le commit `eb01026` et la recette. Le lien entre ce commit et le digest `eb683152…` est déduit de l'historique Git ; il reste à confirmer avec le build Jenkins. Avec une seule version, ce délai est un exemple, pas une tendance.

## Campagne finale

1. Remplir `versions.csv` : révision, SHA complet, numéro de build, digest (vide si aucune image n'est déployée, comme V1).
2. Exporter, sur la machine qui a accès à Jenkins :

   ```sh
   export JENKINS_JOB_URL=http://localhost:8080/job/<nom du job>
   # Si Jenkins demande une connexion : JENKINS_USER et JENKINS_TOKEN, jamais dans le dépôt.
   java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 ExporterEvenements.java versions.csv evenements.csv
   ```

3. Lancer `CalculerLivraison.java` sur `evenements.csv` avec la période de la campagne.

L'export est refusé si le build Jenkins n'a pas construit le SHA annoncé. Les recettes viennent de `deploy/recette/releves.txt`, les rejets des décisions officielles du chantier 05.

## Avant et après : cache Maven

```sh
bash comparer-cache.sh
```

| Cache Maven | Runs | Médiane | Min | Max |
|---|---|---|---|---|
| Vide (avant) | 3 | 213,0 s | 180,9 s | 220,8 s |
| Conservé (après) | 3 | 18,3 s | 17,5 s | 26,2 s |

**Conditions :** poste Windows 11, JDK 21, le 26/12/2026, commande `clean package -DskipTests`. Maven était déjà téléchargé ; seul le dépôt local des dépendances et des plugins était vidé. Les runs alternent cache vide et cache conservé.

**Ce qu'on peut conclure :** sur ce poste, conserver le cache fait passer cette étape de 213 s à 18 s en médiane, et les deux séries ne se recouvrent pas.

**Limites :** trois runs par cas, une seule machine, un temps qui dépend du réseau. Ce ne sont pas des builds Jenkins : les tests, l'image Docker et la vérification de provenance ne sont pas compris. Un agent Jenkins permanent garde déjà son cache ; le gain concerne surtout un agent neuf ou éphémère.
