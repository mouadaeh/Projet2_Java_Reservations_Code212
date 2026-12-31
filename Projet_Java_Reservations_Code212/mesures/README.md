# Chantier 06 : délai et fréquence de livraison

| Fichier | Contenu |
|---|---|
| `evenements-exemple.csv` | Exemple **reconstitué** : le CSV de l'énoncé n'était pas dans le ZIP reçu. Dates, SHA et digest fictifs |
| `evenements-chantier04.csv` | Événements **réels** des deux versions du chantier 04, sans l'heure de fin des builds |
| `versions.csv` | Une ligne par version de la campagne finale |
| `evenements.csv` | Événements **réels** de la campagne finale, exportés le 31/12/2026 |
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

## Versions du chantier 04

```sh
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 CalculerLivraison.java evenements-chantier04.csv 2026-12-26T00:00:00Z 2026-12-27T00:00:00Z
```

Résultat : 3 h 21 min 25 s pour la première version, 6 min 56 s pour la seconde, 2 livraisons le 26/12/2026. Le retour à la première version n'est pas compté comme une livraison. Commits et recettes viennent de Git et de `releves.txt` ; les builds #4 et #5 viennent des journaux Jenkins du chantier 04. Avec deux versions, ces délais sont des exemples, pas une tendance.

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

### Résultat du 31/12/2026

```sh
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 CalculerLivraison.java evenements.csv 2026-12-25T00:00:00Z 2027-01-01T00:00:00Z
```

V2 est la seule version livrée : délai de 6 min 56 s, soit 1 livraison en 7 jours (0,14 par jour). V1 (build #11, en échec) et V3 (build #9, rejetée au chantier 05) sont exclues du délai. V2 est la seconde version du chantier 04 : son délai s'arrête à sa première recette, le 26/12/2026, et le redéploiement du 31/12/2026 ne compte pas.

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
