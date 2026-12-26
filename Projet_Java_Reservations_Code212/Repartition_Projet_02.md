# Répartition du projet 02 : Code 212 Projets

- **Dépôt de travail :** `Projet2_Java_Reservations_Code212`, dossier `Projet_Java_Reservations_Code212/`
- **Source :** `Enonce_Classe_Projet_02_Code212_Projets.pdf`, à la racine du dépôt
- **État constaté le 25/12/2026 :** socle en cours, aucun chantier commencé

**Principe :** le service de réservation est le projet suivi. On ajoute un module `ma.uca.code212.soumissions` qui enregistre ses versions V1, V2 et V3, chacune liée à un vrai commit, un vrai build et une vraie image.

## 1. Vue d'ensemble

| Étape | Sujet | Responsable | Dépend de | Points | État |
|---|---|---|---|---|---|
| Socle | États, suivi des versions, `Jenkinsfile` | Mouad | - | 4 (workflow) | En cours |
| 01 | Mettre en place Jenkins, persister et tester avec PostgreSQL | Btissam | Socle | 2 | À faire |
| 02 | Vérifier le contrat du résultat de build | Btissam | Socle | 2 | À faire |
| 03 | Contrôler la provenance de l'image | Hanane | 01 et 02 pour l'intégration | 2 | Fait |
| 04 | Déployer et restaurer avec GitOps | Mouad | 03 | 2 | À faire |
| 05 | Bloquer une version dégradée | Soufian | 03 | 2 | À faire |
| 06 | Mesurer le délai et la fréquence | Soufian | Campagne finale | 2 | À faire |
| Rapport | PDF, captures, README | Hanane assemble, chacun rédige ses chantiers | Tout | 4 | À faire |

L'énoncé conseille un binôme ou un trinôme : faire confirmer le groupe de quatre par l'encadrant.

## 2. Point de départ réel

| Élément | Dans ce dépôt | Action |
|---|---|---|
| Service de réservation, route `/health` | Oui | - |
| Tests JUnit | Oui, sur les réservations et les soumissions | - |
| `Jenkinsfile` | `Checkout`, `mvn -B clean verify`, rapports JUnit | Chaque chantier ajoute son étape |
| Modèle des soumissions, démonstration V1/V2 | Oui, en mémoire | - |
| `Dockerfile` | **Non** | 03 |
| CSV d'événements d'exemple | **Non** | 06 |
| PostgreSQL, Pact, manifestes, scripts de mesure | **Non** | 01, 02, 04, 05, 06 |

**ZIP de départ :** l'encadrant a demandé de travailler avec le ZIP des TP. On crée donc nous-mêmes ce que l'énoncé dit fourni (modèle de soumissions, démonstration, `Dockerfile`, CSV), et le rapport l'indique.

**Code réutilisable :** notre dépôt des TP (`Projet_Java_Reservations_Code212`) contenait déjà le module `soumissions` et ses tests. Ils ont été copiés ici, mais ses commits, builds et captures ne prouvent rien pour ce dépôt. Ne pas copier son `Jenkinsfile` tel quel : SonarQube et le double JDK ne sont pas demandés par cet énoncé.

## 3. Socle (Mouad, en premier)

**`Jenkinsfile`**
- [x] Exécuter Maven dans `dir('Projet_Java_Reservations_Code212')`, car le `pom.xml` n'est pas à la racine.
- [x] Publier `target/surefire-reports/TEST-*.xml` avec `junit`, dans un bloc `post { always }`.

**Module `soumissions`**
- [x] Reprendre `Soumission`, `Statut`, `ResultatBuild`, `ServiceSoumissions`, `DepotSoumissions` et `DepotSoumissionsMemoire`.
- [x] Reprendre leurs tests et la démonstration V1/V2 en mémoire.
- [x] Vérifier les refus : résultat d'un autre SHA, digest différent du digest approuvé, label hors de `READY`.

```text
VERIFYING -> TO_FIX
VERIFYING -> VERIFIED -> DEPLOYING -> READY -> Product Label
                         DEPLOYING -> DEPLOY_FAILED
```

**Reste à faire (Mouad)**
- [ ] Commiter et pousser le socle, pour que Btissam puisse commencer.

**Terminé quand :** le socle est sur GitHub, ses tests passent et la démonstration affiche le parcours V1/V2.

**Où se brancher**

| Chantier | Point d'entrée |
|---|---|
| 01 | Nouvelle classe PostgreSQL qui implémente `DepotSoumissions` |
| 02 | L'adaptateur HTTP renvoie un `ResultatBuild` (`commit`, `buildNumber`, `passed`) |
| 03 | `autoriser(projet, revision, digest)` |
| 04 et 05 | `enregistrerRecette(projet, revision, digestObserve, sain)` |

## 4. Chantiers

### Chantier 01 : PostgreSQL (Btissam)

**But :** prouver que la persistance est réellement testée.

**D'abord : dépôt et Jenkins**
- [ ] Retirer de Git `.DS_Store`, `.idea/` et `~$onces_TP_Jenkins_Java.docx`, et les ajouter à un `.gitignore` à la racine.
- [ ] Créer le job Jenkins avec le Script Path `Projet_Java_Reservations_Code212/Jenkinsfile`.
- [ ] Installer le plugin Timestamper et donner à l'agent un accès à Docker (nécessaire à Testcontainers).
- [ ] Construire le commit de tête de la branche, pas une fusion temporaire de PR : sinon le SHA construit n'est pas celui de la soumission.
- [ ] Obtenir un premier build vert, avec les 23 tests affichés.

**Ensuite : PostgreSQL**
- [ ] Ajouter le pilote PostgreSQL, Flyway (avec son module PostgreSQL) et Testcontainers au `pom.xml`.
- [ ] Créer `src/main/resources/db/migration/V1__soumissions.sql` : projet, révision, SHA, statut, build, digest, label, unicité projet/révision.
- [ ] Écrire `DepotSoumissionsPostgres`.
- [ ] Écrire les tests `*IT` avec une base éphémère, lancés par Failsafe pendant `verify` :
  - V1 et V2 conservées séparément ;
  - doublon projet/révision refusé ;
  - build d'un autre SHA refusé, ligne inchangée ;
  - même résultat reçu deux fois sans effet supplémentaire.
- [ ] Écrire la commande `SuiviSoumissions` (soumettre, résultat, autoriser, recette, label, lister), qui enregistre les vraies versions dans PostgreSQL. Elle est nécessaire à la campagne finale.
- [ ] Publier aussi `target/failsafe-reports/TEST-*.xml`.
- [ ] Inclure les dépendances dans le JAR (par exemple `maven-shade-plugin`, en fusionnant `META-INF/services`) : le JAR actuel n'en contient aucune.
- [ ] Casser la migration : build rouge et livraison non exécutée. La rétablir et relancer la même suite.

**Preuves :** rapport rouge, rapport vert, nom de la migration ou du test en cause.

### Chantier 02 : contrat Pact (Btissam)

**But :** un changement de format du résultat de build bloque la promotion.

- [ ] Écrire l'adaptateur consommateur, qui lit un GET contenant `commit`, `buildNumber` et `passed`.
- [ ] Générer le contrat avec le test du consommateur, et conserver le fichier JSON dans le dépôt.
- [ ] Écrire un petit fournisseur HTTP de test avec `HttpServer`.
- [ ] Ajouter au `Jenkinsfile` une étape `Contrat Pact` qui vérifie le fournisseur, avant toute publication d'image.
- [ ] Retirer `commit` de la réponse du fournisseur : étape rouge, promotion non exécutée. Puis le rétablir.
- [ ] Garder à part le test métier qui refuse un SHA différent de celui de la soumission.

**Preuves :** Pact rouge avec le champ manquant, Pact vert, étape de promotion non exécutée.

### Chantier 03 : provenance de l'image (Hanane, fait)

**But :** prouver que l'image contrôlée est celle du build validé.

- [x] Rendre l'adresse d'écoute configurable dans `Application` : `127.0.0.1` rend le service injoignable depuis l'extérieur du conteneur.
- [x] Écrire le `Dockerfile` : JRE 17, JAR produit par `mvn clean verify`, utilisateur non root.
- [x] Publier l'image dans le registre (`localhost:5000/reservations:<SHA>`) avec le SHA du commit en tag, et relever son digest (`sha256:2eaadec6b812765ec28ceed9d5e2e9237e587e25702b9fbdc8ecea0af35d908c`).
- [x] Produire un SBOM CycloneDX (`cyclonedx-maven-plugin`, `target/bom.json`) et écrire son périmètre (JAR applicatif shaded et ses dépendances Maven).
- [x] Créer une attestation (`target/provenance-attestation.json`) liant SHA, numéro de build et digest (variante manifeste de provenance archivé par Jenkins avec empreinte SHA-256).
- [x] Vérifier l'attestation et le digest attendu avant promotion (build `#2` accepté). Soumettre une autre image/digest pour provoquer un refus (build `#4` avec `SIMULER_MAUVAIS_DIGEST=true`, livraison bloquée).

**Preuves :** digest dans le registre (`#2`), SBOM (`bom.json`), attestation (`provenance-attestation.json`), journaux du cas accepté (`#2`) et du cas refusé (`#4`), commit `f9d1a05`.

### Chantier 04 : GitOps (Mouad)

**But :** déployer par Git et revenir à la version précédente de façon reproductible.

- [ ] Écrire les manifestes dans `deploy/recette/` : Deployment, Service, sondes sur `/health`, image déclarée par digest (`image@sha256:...`).
- [ ] Changer le digest dans une PR, fusionnée seulement après la vérification du 03.
- [ ] Déployer, puis relever la révision Git de configuration, le digest réellement lancé et la réponse de `/health`.
- [ ] Remettre le digest précédent par `git revert`, redéployer, refaire les mêmes relevés.

| Mode | Contenu |
|---|---|
| Avec cluster | Kubernetes local et Argo CD : captures de la synchronisation |
| Sans cluster (accepté par l'énoncé) | Diff des manifestes, puis script de recette locale qui lit le digest dans le manifeste et lance ce conteneur |

**Preuves :** les deux révisions Git, l'image observée à chaque fois, le retour à l'image précédente.

### Chantier 05 : version dégradée (Soufian)

**But :** arrêter une version trop lente avec une règle chiffrée.

- [ ] Fixer et committer la règle **avant** la mesure : métrique, seuil, durée d'observation, nombre minimal de requêtes. Exemple à ajuster : p95 de `/materiels` sous 200 ms, pendant 60 s, au moins 300 requêtes.
- [ ] Préparer la variante ralentie dans un **commit distinct**. Une simple variable d'environnement garderait le même digest, donc V3 ne serait pas une autre version.
- [ ] Écrire le script qui mesure, applique le seuil et arrête la version dégradée. Trop peu de requêtes signifie « pas de décision », pas « succès ».
- [ ] Vérifier que la version stable répond toujours après l'arrêt.

| Mode | Contenu |
|---|---|
| Avec cluster | Candidate exposée à une fraction du trafic (par exemple 20 %) avec Argo Rollouts et Prometheus |
| Sans cluster (accepté par l'énoncé) | Deux conteneurs locaux sous la même charge ; écrire que c'est une **simulation** du déploiement progressif |

**Preuves :** mesures des deux versions, seuil, décision, mode réellement exécuté.

### Chantier 06 : délai et fréquence (Soufian)

**But :** un calcul que le correcteur peut refaire.

- [ ] Créer un CSV d'exemple dans `mesures/` (V1 non livrée, V2 livrée en 13 minutes) et le signaler comme reconstitué.
- [ ] Écrire le script et vérifier qu'il trouve 13 minutes pour V2 et exclut V1 du délai.
- [ ] Exporter nos événements : `revision, sha, build, digest, evenement, horodatage UTC`.
- [ ] Calculer le délai commit-recette (versions livrées seulement) et la fréquence sur une période explicite.
- [ ] Comparer des runs avant et après une amélioration, par exemple le cache Maven. Donner la taille des échantillons, l'état des caches et les limites de la conclusion.

**Preuves :** tableau ou graphique, export des événements, script et commande pour le relancer.

## 5. Campagne finale V1, V2, V3 (tous ensemble)

À lancer quand 01 à 05 sont fusionnés. L'image de V2 est construite depuis le commit de V2 : ce commit doit donc déjà contenir le `Dockerfile` et le pipeline complet.

| Ordre | Action | État attendu | À relever |
|---|---|---|---|
| 0 | Déployer une version de référence, antérieure à V1 | Hors parcours | Digest de référence |
| 1 | Soumettre V1, commit avec la migration cassée | `VERIFYING` → `TO_FIX` | SHA, build rouge |
| 2 | Soumettre V2, commit corrigé | `VERIFYING` → `VERIFIED` | SHA, build vert |
| 3 | Tenter le label sur V2 | Refus | Message d'erreur |
| 4 | Autoriser l'image attestée de V2 | `DEPLOYING` | Digest approuvé |
| 5 | Déployer V2, vérifier digest et santé | `READY` | Révision Git, digest observé |
| 6 | Attribuer le Product Label à V2 | Label lié au SHA et au digest | Ligne en base |
| 7 | Revenir à la référence, puis redéployer V2 (04) | V2 reste `READY` | Révisions Git, digests |
| 8 | Soumettre V3 (ralentie), tests verts, image autorisée | `DEPLOYING` | SHA, build, digest |
| 9 | Appliquer le seuil à V3 (05) | `DEPLOY_FAILED` | Mesures, décision, V2 accessible |
| 10 | Exporter les événements (06) | - | CSV, tableau |

V1 et V3 restent sur des branches de démonstration, jamais fusionnées dans `main`. Ne pas supprimer ces branches et ne pas réécrire leur historique : leurs SHA sont des preuves.

## 6. Ordre de travail

1. **Socle** (Mouad). Les autres préparent en parallèle : Hanane le `Dockerfile` et le registre, Soufian le script du 06, Btissam la migration SQL.
2. **01 puis 02** (Btissam).
3. **03** (Hanane), en priorité, car il débloque 04 et 05.
4. **04** (Mouad) et **05** (Soufian) en parallèle.
5. **Campagne finale**, puis calculs du **06** sur ses événements.
6. **Rapport** et relecture croisée.

Si la charge de Btissam ou de Soufian (deux chantiers chacun) bloque l'avancement, Hanane reprend le 02 ou le script du 06.

## 7. À décider avant de commencer

| Question | Proposition |
|---|---|
| Jenkins de référence | Un seul pour toutes les preuves, avec accès à Docker |
| Registre | Un registre local sur la machine de ce Jenkins, joignable par tous |
| Cluster | Viser d'abord le mode sans cluster ; Kubernetes et Argo CD seulement si le temps le permet |
| Base du suivi | Un PostgreSQL durable pour la campagne, distinct de la base éphémère des tests |

## 8. Livrables

**Dépôt**
- [ ] Sources, tests, `Jenkinsfile`, migrations, contrat Pact, `Dockerfile`, manifestes
- [ ] Scripts de mesure, CSV, SBOM, attestation, journaux utiles
- [ ] README : prérequis, commandes pour tout relancer
- [ ] Aucun mot de passe ni jeton

**Rapport PDF**
- [ ] Page d'ouverture : workflow et prérequis réellement utilisés
- [ ] Une section par chantier : modification, résultat attendu, preuve observée, interprétation
- [ ] Synthèse finale V1, V2 et V3
- [ ] Distinction claire entre ce qui est exécuté et ce qui est simulé

| N° | Capture ou trace obligatoire | Ce qu'elle doit prouver | Responsable |
|---|---|---|---|
| 1 | Tests Jenkins rouge puis vert | La persistance est réellement testée | Btissam |
| 2 | Rapports Pact incompatible et compatible | Le changement de contrat bloque la promotion | Btissam |
| 3 | Digest, preuve de provenance et refus | L'image contrôlée est celle du build validé | Hanane |
| 4 | Révisions et état de recette | Le retour à la version précédente est reproductible | Mouad |
| 5 | Mesures stable et dégradée | La décision est traçable, avec le seuil retenu | Soufian |
| 6 | Tableau avec données et résultat | Le calcul peut être reproduit | Soufian |

## 9. Règles communes

- Un chantier = une branche (`feature/ch01-postgresql`) = une PR relue par un autre membre.
- Fusion dans `main` seulement après un build vert, sans squash, pour garder les SHA.
- Prévenir l'équipe avant de modifier `Jenkinsfile`, `pom.xml` ou `Application.java`.
- Faire la capture rouge **avant** de corriger.
- Légender chaque capture : numéro du chantier, numéro de build ou SHA, action réalisée, ce qu'elle prouve.
- Cocher une case seulement quand le travail est dans ce dépôt et que sa preuve est enregistrée.
