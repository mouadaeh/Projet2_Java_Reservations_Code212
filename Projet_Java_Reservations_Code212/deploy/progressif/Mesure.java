import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.locks.LockSupport;

/**
 * Envoie la même charge à deux versions, puis applique la règle. Lancé par comparer.sh :
 * java Mesure.java regle.properties URL_STABLE URL_CANDIDATE DOSSIER
 * Code de sortie : 0 acceptée, 10 rejetée, 20 pas de décision. Tout autre code est une panne.
 */
public class Mesure {
    record Requete(String version, long envoiMs, double latenceMs, int statut) {}

    record Bilan(int nombre, double erreursPourcent, double mediane, double percentile) {}

    public static void main(String[] args) throws Exception {
        var regle = new Properties();
        try (var lecteur = Files.newBufferedReader(Path.of(args[0]))) {
            regle.load(lecteur);
        }
        var dossier = Path.of(args[3]);
        var client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofMillis(entier(regle, "delai.max.ms"))).build();
        var stable = requete(args[1], regle);
        var candidate = requete(args[2], regle);

        for (int i = 0; i < entier(regle, "chauffe.requetes"); i++) {
            CompletableFuture.allOf(envoyer(client, stable, "stable", 0),
                envoyer(client, candidate, "candidate", 0)).join();
        }

        var requetes = charger(client, stable, candidate, regle);
        ecrire(dossier.resolve("requetes.csv"), requetes);

        var bilanStable = bilan(requetes, "stable", regle);
        var bilanCandidate = bilan(requetes, "candidate", regle);
        int code = decider(bilanStable, bilanCandidate, regle, dossier);
        System.exit(code);
    }

    /** Cadence fixe : une réponse lente ne retarde pas les envois suivants, donc la charge reste la même. */
    private static List<Requete> charger(HttpClient client, HttpRequest stable, HttpRequest candidate,
                                         Properties regle) {
        long cadence = entier(regle, "requetes.par.seconde");
        long total = entier(regle, "duree.s") * cadence;
        var envois = new ArrayList<CompletableFuture<Requete>>();
        long debut = System.nanoTime();
        for (long i = 0; i < total; i++) {
            long prevu = debut + i * 1_000_000_000L / cadence;
            for (long reste; (reste = prevu - System.nanoTime()) > 0; ) {
                LockSupport.parkNanos(reste);
            }
            long envoiMs = (System.nanoTime() - debut) / 1_000_000;
            // L'ordre alterne pour n'avantager aucune version.
            if (i % 2 == 0) {
                envois.add(envoyer(client, stable, "stable", envoiMs));
                envois.add(envoyer(client, candidate, "candidate", envoiMs));
            } else {
                envois.add(envoyer(client, candidate, "candidate", envoiMs));
                envois.add(envoyer(client, stable, "stable", envoiMs));
            }
        }
        return envois.stream().map(CompletableFuture::join).toList();
    }

    /** Une erreur ou un délai dépassé donne le statut 0 et garde sa durée. */
    private static CompletableFuture<Requete> envoyer(HttpClient client, HttpRequest requete,
                                                      String version, long envoiMs) {
        long depart = System.nanoTime();
        return client.sendAsync(requete, BodyHandlers.ofByteArray()).handle((reponse, erreur) ->
            new Requete(version, envoiMs, (System.nanoTime() - depart) / 1e6,
                erreur == null ? reponse.statusCode() : 0));
    }

    private static Bilan bilan(List<Requete> requetes, String version, Properties regle) {
        var siennes = requetes.stream().filter(r -> r.version().equals(version)).toList();
        if (siennes.isEmpty()) {
            return new Bilan(0, 0, 0, 0);
        }
        var latences = new ArrayList<>(siennes.stream().map(Requete::latenceMs).toList());
        Collections.sort(latences);
        long erreurs = siennes.stream().filter(r -> r.statut() != 200).count();
        return new Bilan(siennes.size(), 100.0 * erreurs / siennes.size(),
            rang(latences, 50), rang(latences, entier(regle, "percentile")));
    }

    /** Méthode du rang le plus proche : la valeur est toujours une latence réellement mesurée. */
    private static double rang(List<Double> triees, long percentile) {
        return triees.get((int) Math.ceil(percentile / 100.0 * triees.size()) - 1);
    }

    private static int decider(Bilan stable, Bilan candidate, Properties regle, Path dossier)
        throws IOException {
        long minimum = entier(regle, "requetes.min");
        String decision;
        String motif;
        int code;
        if (stable.nombre() < minimum || candidate.nombre() < minimum) {
            decision = "PAS DE DECISION";
            motif = "moins de " + minimum + " requêtes par version";
            code = 20;
        } else if (!respecte(stable, regle)) {
            decision = "PAS DE DECISION";
            motif = "la version stable ne respecte pas la règle : mesure non fiable";
            code = 20;
        } else if (!respecte(candidate, regle)) {
            decision = "REJETEE";
            motif = "la version candidate dépasse la limite de latence ou d'erreurs";
            code = 10;
        } else {
            decision = "ACCEPTEE";
            motif = "les deux versions respectent la règle";
            code = 0;
        }
        var p = "p" + entier(regle, "percentile");
        var texte = String.format(Locale.ROOT, """
            Règle     : %s de %s < %d ms, erreurs <= %d %%, %d s à %d requêtes/s, minimum %d requêtes
            Stable    : %s
            Candidate : %s
            Décision  : %s
            Motif     : %s
            """, p, regle.getProperty("route"), entier(regle, "seuil.ms"),
            entier(regle, "erreurs.max.pourcent"), entier(regle, "duree.s"),
            entier(regle, "requetes.par.seconde"), minimum,
            decrire(stable, p), decrire(candidate, p), decision, motif);
        Files.writeString(dossier.resolve("mesures.txt"), texte);
        return code;
    }

    private static boolean respecte(Bilan bilan, Properties regle) {
        return bilan.percentile() < entier(regle, "seuil.ms")
            && bilan.erreursPourcent() <= entier(regle, "erreurs.max.pourcent");
    }

    private static String decrire(Bilan bilan, String p) {
        return String.format(Locale.ROOT, "%d requêtes, médiane %.1f ms, %s %.1f ms, erreurs %.1f %%",
            bilan.nombre(), bilan.mediane(), p, bilan.percentile(), bilan.erreursPourcent());
    }

    private static void ecrire(Path fichier, List<Requete> requetes) throws IOException {
        var lignes = new ArrayList<String>();
        lignes.add("version,envoi_ms,latence_ms,statut");
        requetes.forEach(r -> lignes.add(String.format(Locale.ROOT, "%s,%d,%.3f,%d",
            r.version(), r.envoiMs(), r.latenceMs(), r.statut())));
        Files.write(fichier, lignes);
    }

    private static HttpRequest requete(String adresse, Properties regle) {
        return HttpRequest.newBuilder(URI.create(adresse + regle.getProperty("route")))
            .timeout(Duration.ofMillis(entier(regle, "delai.max.ms"))).GET().build();
    }

    private static long entier(Properties regle, String cle) {
        var valeur = regle.getProperty(cle);
        if (valeur == null) {
            throw new IllegalArgumentException("Règle incomplète : " + cle);
        }
        return Long.parseLong(valeur.trim());
    }
}
