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
