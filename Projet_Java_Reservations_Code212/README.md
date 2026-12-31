# Réservation de matériel · Code 212

Service Java 17 pour un catalogue de matériel et la réservation de créneaux. Le domaine gère les réservations, les conflits horaires et les annulations en mémoire. Le serveur HTTP de démonstration expose trois routes GET et écoute uniquement sur la machine locale. Les opérations métier de création et d’annulation sont couvertes par les tests et restent dans le service Java.

## Démarrage local

Avec un JDK 17+, Maven 3.9+ et accès à Maven Central ou au miroir de l’établissement pour le premier build :

```sh
mvn -B clean verify
java -jar target/reservations-1.0.0.jar 8080
```

Depuis un second terminal :

```sh
curl -fsS http://127.0.0.1:8080/health
curl -fsS http://127.0.0.1:8080/materiels
curl -fsS http://127.0.0.1:8080/reservations
```

La première commande renvoie `ok`. Le catalogue contient trois matériels et une réservation de démonstration apparaît dans la liste. Arrêtez le serveur avec Ctrl+C.

## Jenkins

Versionnez le contenu de cette archive à la racine d’un dépôt Git. Utilisez un agent Linux disposant de Git, du JDK 17+ et de Maven dans le PATH. Si plusieurs agents ont des configurations différentes, remplacez `agent any` par un bloc `agent { label 'LABEL_DU_LABO' }`. Créez un job Pipeline avec **Pipeline script from SCM**, sélectionnez Git et indiquez `Jenkinsfile` comme chemin du script. Le pipeline initial récupère les sources et lance Maven. Les TP indiquent les étapes à ajouter au fil des séances.


## Tests

Docker doit être démarré : les tests PostgreSQL créent une base éphémère avec Testcontainers. Le Maven Wrapper télécharge Maven, seul le JDK 17+ est à installer. Sous Windows, remplacez `./mvnw` par `.\mvnw.cmd`.

```sh
./mvnw -B clean verify
```

## Contrat du résultat de build

Le consommateur `ClientResultatBuild` lit `GET /builds/{numéro}`, qui renvoie `commit`, `buildNumber` et `passed`. `ContratConsommateurTest` génère le contrat dans `contrats/` pendant `verify`. Il faut commiter ce fichier quand il change.

La vérification du fournisseur est séparée, pour que Jenkins l'affiche dans l'étape « Contrat Pact » et bloque la livraison si elle échoue :

```sh
./mvnw -B test-compile surefire:test@contrat-pact
```

Le fournisseur est un serveur HTTP de test : il simule le service qui publierait les résultats de Jenkins.

## Suivi des soumissions

La commande `SuiviSoumissions` enregistre les versions dans PostgreSQL. La connexion se configure avec `SUIVI_DB_URL`, `SUIVI_DB_USER` et `SUIVI_DB_PASSWORD`. Sans argument, elle affiche son aide :

```sh
java -cp target/reservations-1.0.0.jar ma.uca.code212.soumissions.SuiviSoumissions
```

## Délai et fréquence de livraison

Le dossier `mesures/` contient l'export des événements, le calcul du délai commit-recette et la comparaison avec et sans cache Maven. Commandes et résultats : [mesures/README.md](mesures/README.md).

## Recette GitOps

L'image à déployer est déclarée par son digest dans `deploy/recette/deployment.yaml`. Sans cluster, `deployer.sh` lit ce digest, lance le conteneur et vérifie `/health`.

Prérequis : Docker, Git, `curl` et un registre local :

```sh
docker run -d --name registry --restart unless-stopped \
  -p 127.0.0.1:5000:5000 -v registry-data:/var/lib/registry registry:2
```

Le registre est propre à chaque machine. Sur un nouveau poste, lancez d'abord le pipeline Jenkins, puis reportez dans le manifeste le digest affiché sur la ligne `Image publiee`.

Déployer la version déclarée dans Git :

```sh
bash deploy/recette/deployer.sh
```

L'application répond sur `http://localhost:8088`. Chaque déploiement ajoute un relevé dans `deploy/recette/releves.txt`.

Changer de version : modifiez le digest dans une pull request, fusionnez-la après la validation de la provenance, puis relancez le script.

Revenir à la version précédente :

```sh
git revert --no-edit <commit qui a changé le digest>
bash deploy/recette/deployer.sh
```

## Version dégradée

`deploy/progressif/comparer.sh` compare la version stable à une candidate sous la même charge et arrête la candidate si elle dépasse le seuil. Règle, commandes et préparation de V3 : [deploy/progressif/README.md](deploy/progressif/README.md).
