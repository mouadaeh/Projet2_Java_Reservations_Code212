import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Délai commit-recette et fréquence de livraison.
 * java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 CalculerLivraison.java evenements.csv DEBUT FIN
 * DEBUT (inclus) et FIN (exclue) sont des instants UTC, par exemple 2026-12-15T00:00:00Z.
 *
 * Une version est livrée à sa première RECETTE_REUSSIE. Les redéploiements ne comptent pas.
 */
public class CalculerLivraison {
    record Evenement(String revision, String sha, String build, String digest, String type, Instant date) {}

    public static void main(String[] args) throws IOException {
        if (args.length != 3) {
            System.err.println("Usage : CalculerLivraison.java evenements.csv DEBUT FIN");
            System.exit(2);
        }
        var debut = Instant.parse(args[1]);
        var fin = Instant.parse(args[2]);
        exiger(debut.isBefore(fin), "La période est vide");

        var versions = new LinkedHashMap<String, List<Evenement>>();
        for (var evenement : lire(Path.of(args[0]))) {
            versions.computeIfAbsent(evenement.revision(), cle -> new ArrayList<>()).add(evenement);
        }

        System.out.printf("%-10s %-8s %-6s %-21s %-21s %s%n",
            "Révision", "Commit", "Build", "Commit (UTC)", "Recette (UTC)", "Délai");
        var delais = new ArrayList<Duration>();
        for (var version : versions.entrySet()) {
            var evenements = version.getValue();
            verifier(version.getKey(), evenements);
            var commit = premier(evenements, "COMMIT");
            var recette = premier(evenements, "RECETTE_REUSSIE");
            exiger(commit != null, version.getKey() + " : événement COMMIT absent");
            var resultat = "non livrée, hors du délai";
            if (recette != null) {
                var delai = Duration.between(commit.date(), recette.date());
                exiger(!delai.isNegative(), version.getKey() + " : recette antérieure au commit");
                boolean dansLaPeriode = !recette.date().isBefore(debut) && recette.date().isBefore(fin);
                if (dansLaPeriode) {
                    delais.add(delai);
                }
                resultat = lisible(delai) + (dansLaPeriode ? "" : " (hors période, non comptée)");
            }
            System.out.printf("%-10s %-8s %-6s %-21s %-21s %s%n", version.getKey(),
                commit.sha().substring(0, 7), build(evenements), commit.date(),
                recette == null ? "-" : recette.date(), resultat);
        }

        double jours = Duration.between(debut, fin).toSeconds() / 86400.0;
        System.out.printf("%nPériode   : %s à %s (%s jours)%n", debut, fin, nombre(jours));
        System.out.printf("Livrées   : %d version(s) sur %d%n", delais.size(), versions.size());
        System.out.printf("Fréquence : %s livraison(s) par jour%n", nombre(delais.size() / jours));
        if (!delais.isEmpty()) {
            Collections.sort(delais);
            int n = delais.size();
            var mediane = delais.get((n - 1) / 2).plus(delais.get(n / 2)).dividedBy(2);
            System.out.printf("Délai     : médiane %s, min %s, max %s (n = %d)%n",
                lisible(mediane), lisible(delais.get(0)), lisible(delais.get(n - 1)), n);
        }
    }

    private static List<Evenement> lire(Path fichier) throws IOException {
        var lignes = Files.readAllLines(fichier);
        exiger(!lignes.isEmpty() && lignes.get(0).equals("revision,sha,build,digest,evenement,horodatage"),
            "En-tête CSV inattendu");
        var evenements = new ArrayList<Evenement>();
        for (var ligne : lignes.subList(1, lignes.size())) {
            if (ligne.isBlank()) {
                continue;
            }
            var champs = ligne.split(",", -1);
            exiger(champs.length == 6, "Ligne invalide : " + ligne);
            exiger(champs[1].matches("[0-9a-f]{40}"), "SHA invalide : " + ligne);
            exiger(List.of("COMMIT", "BUILD_REUSSI", "BUILD_ECHEC", "RECETTE_REUSSIE", "RECETTE_ECHEC")
                .contains(champs[4]), "Événement inconnu : " + ligne);
            evenements.add(new Evenement(champs[0], champs[1], champs[2], champs[3], champs[4],
                Instant.parse(champs[5])));
        }
        return evenements;
    }

    /** Commit, build et image d'une même révision doivent rester les mêmes d'un événement à l'autre. */
    private static void verifier(String revision, List<Evenement> evenements) {
        Map<String, String> vus = new HashMap<>();
        for (var e : evenements) {
            for (var champ : Map.of("sha", e.sha(), "build", e.build(), "digest", e.digest()).entrySet()) {
                var avant = champ.getValue().isEmpty() ? null : vus.putIfAbsent(champ.getKey(), champ.getValue());
                exiger(avant == null || avant.equals(champ.getValue()),
                    revision + " : deux valeurs différentes pour " + champ.getKey());
            }
        }
    }

    private static Evenement premier(List<Evenement> evenements, String type) {
        return evenements.stream().filter(e -> e.type().equals(type))
            .min(java.util.Comparator.comparing(Evenement::date)).orElse(null);
    }

    private static String build(List<Evenement> evenements) {
        return evenements.stream().map(Evenement::build).filter(b -> !b.isEmpty()).findFirst().orElse("-");
    }

    private static String lisible(Duration duree) {
        return duree.toHours() > 0
            ? String.format("%d h %02d min %02d s", duree.toHours(), duree.toMinutesPart(), duree.toSecondsPart())
            : String.format("%d min %02d s", duree.toMinutes(), duree.toSecondsPart());
    }

    private static String nombre(double valeur) {
        return String.format(Locale.ROOT, "%.2f", valeur);
    }

    private static void exiger(boolean condition, String message) {
        if (!condition) {
            System.err.println("Refus : " + message);
            System.exit(1);
        }
    }
}
