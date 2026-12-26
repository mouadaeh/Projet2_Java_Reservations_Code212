import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Construit le CSV des événements à partir des sources réelles : Git, Jenkins et la recette.
 * À lancer depuis le dossier mesures :
 * java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 ExporterEvenements.java versions.csv evenements.csv
 *
 * JENKINS_JOB_URL : adresse du job, par exemple http://localhost:8080/job/projet2.
 * JENKINS_USER et JENKINS_TOKEN : seulement si Jenkins demande une connexion.
 */
public class ExporterEvenements {
    private static final Path RELEVES = Path.of("../deploy/recette/releves.txt");
    private static final Path DECISIONS = Path.of("../deploy/progressif/resultats");

    public static void main(String[] args) throws Exception {
        if (args.length != 2) {
            System.err.println("Usage : ExporterEvenements.java versions.csv evenements.csv");
            System.exit(2);
        }
        var sortie = new ArrayList<String>();
        sortie.add("revision,sha,build,digest,evenement,horodatage");
        var lignes = Files.readAllLines(Path.of(args[0]));
        exiger(!lignes.isEmpty() && lignes.get(0).equals("revision,sha,build,digest"), "En-tête inattendu");
        for (var ligne : lignes.subList(1, lignes.size())) {
            if (!ligne.isBlank()) {
                var v = ligne.split(",", -1);
                exiger(v.length == 4, "Ligne invalide : " + ligne);
                exporter(v[0], v[1], v[2], v[3], sortie);
            }
        }
        Files.write(Path.of(args[1]), sortie);
        System.out.println((sortie.size() - 1) + " événement(s) dans " + args[1]);
    }

    private static void exporter(String revision, String sha, String build, String digest,
                                 List<String> sortie) throws Exception {
        sortie.add(String.join(",", revision, sha, "", "", "COMMIT", utc(git("show", "-s", "--format=%cI", sha))));
        if (build.isEmpty()) {
            System.err.println("Attention : " + revision + " sans numéro de build, événement Jenkins absent");
        } else {
            sortie.add(String.join(",", revision, sha, build, "", evenementBuild(build, sha)));
        }
        if (!digest.isEmpty()) {
            for (var recette : recettes(digest)) {
                sortie.add(String.join(",", revision, sha, build, digest, recette));
            }
        }
    }

    /** Le build doit avoir construit le commit annoncé, sinon l'export est refusé. */
    private static String evenementBuild(String build, String sha) throws Exception {
        var job = System.getenv("JENKINS_JOB_URL");
        exiger(job != null, "JENKINS_JOB_URL absente");
        var requete = HttpRequest.newBuilder(URI.create(job.replaceAll("/+$", "") + "/" + build
            + "/api/json?tree=result,timestamp,duration,actions%5BlastBuiltRevision%5BSHA1%5D%5D"));
        if (System.getenv("JENKINS_USER") != null) {
            var acces = System.getenv("JENKINS_USER") + ":" + System.getenv("JENKINS_TOKEN");
            requete.header("Authorization", "Basic "
                + Base64.getEncoder().encodeToString(acces.getBytes(StandardCharsets.UTF_8)));
        }
        var reponse = HttpClient.newHttpClient().send(requete.build(), BodyHandlers.ofString());
        exiger(reponse.statusCode() == 200, "Jenkins répond " + reponse.statusCode() + " pour le build " + build);
        var json = reponse.body();
        exiger(json.contains("\"SHA1\":\"" + sha + "\""), "Le build " + build + " n'a pas construit " + sha);
        var fin = Instant.ofEpochMilli(Long.parseLong(champ(json, "\"timestamp\":(\\d+)"))
            + Long.parseLong(champ(json, "\"duration\":(\\d+)")));
        var resultat = champ(json, "\"result\":\"?(\\w+)");
        exiger(!resultat.equals("null"), "Le build " + build + " n'est pas terminé");
        return (resultat.equals("SUCCESS") ? "BUILD_REUSSI," : "BUILD_ECHEC,") + fin.truncatedTo(ChronoUnit.SECONDS);
    }

    /** Relevés du chantier 04 (recette saine) et décisions officielles du chantier 05 (rejet). */
    private static List<String> recettes(String digest) throws IOException {
        var evenements = new ArrayList<String>();
        for (var releve : Files.readString(RELEVES).replace("\r", "").split("---\n")) {
            if (releve.contains("@" + digest)) {
                boolean conforme = champ(releve, "Voulu +: (.*)").endsWith("@" + digest)
                    && champ(releve, "Lancé +: (.*)").contains("@" + digest)
                    && champ(releve, "Health +: (.*)").equals("ok");
                evenements.add((conforme ? "RECETTE_REUSSIE," : "RECETTE_ECHEC,") + utc(champ(releve, "Date +: (.*)")));
            }
        }
        if (Files.isDirectory(DECISIONS)) {
            try (var fichiers = Files.walk(DECISIONS)) {
                for (var fichier : fichiers.filter(f -> f.endsWith("decision.txt")).sorted().toList()) {
                    var texte = Files.readString(fichier).replace("\r", "");
                    if (texte.contains("Mode      : OFFICIEL") && texte.contains("Décision  : REJETEE")
                        && champ(texte, "Image candidate : (.*)").endsWith("@" + digest)) {
                        evenements.add("RECETTE_ECHEC," + utc(champ(texte, "Date +: (.*)")));
                    }
                }
            }
        }
        return evenements;
    }

    private static String git(String... args) throws Exception {
        var commande = new ArrayList<>(List.of("git"));
        commande.addAll(List.of(args));
        var processus = new ProcessBuilder(commande).redirectError(ProcessBuilder.Redirect.INHERIT).start();
        var texte = new String(processus.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
        exiger(processus.waitFor() == 0, "Commande Git en échec");
        return texte;
    }

    private static String utc(String date) {
        return OffsetDateTime.parse(date).toInstant().toString();
    }

    private static String champ(String texte, String expression) {
        var resultat = Pattern.compile(expression).matcher(texte);
        exiger(resultat.find(), "Champ introuvable : " + expression);
        return resultat.group(1).strip();
    }

    private static void exiger(boolean condition, String message) {
        if (!condition) {
            System.err.println("Refus : " + message);
            System.exit(1);
        }
    }
}
