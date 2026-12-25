package ma.uca.code212.soumissions;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.util.Objects;
import java.util.function.Predicate;

/** Adaptateur consommateur : lit un résultat de build par GET /builds/{numéro}. */
public final class ClientResultatBuild {
    private static final Duration DELAI = Duration.ofSeconds(10);

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(DELAI).build();
    private final String adresse;

    /** @param adresse adresse du fournisseur, sans barre finale, par exemple http://localhost:9000 */
    public ClientResultatBuild(String adresse) {
        this.adresse = Objects.requireNonNull(adresse, "Adresse obligatoire");
    }

    /** Lève UncheckedIOException si le fournisseur est injoignable ou si sa réponse est inutilisable. */
    public ResultatBuild lire(int buildNumber) {
        var requete = HttpRequest.newBuilder(URI.create(adresse + "/builds/" + buildNumber))
            .header("Accept", "application/json").timeout(DELAI).GET().build();
        try {
            var reponse = http.send(requete, BodyHandlers.ofString());
            if (reponse.statusCode() != 200) {
                throw new IOException("Statut HTTP " + reponse.statusCode() + " pour le build " + buildNumber);
            }
            return versResultat(reponse.body(), buildNumber);
        } catch (IOException erreur) {
            throw new UncheckedIOException(erreur);
        } catch (InterruptedException erreur) {
            Thread.currentThread().interrupt();
            throw new UncheckedIOException(new IOException("Lecture du build interrompue", erreur));
        }
    }

    private static ResultatBuild versResultat(String corps, int buildDemande) throws IOException {
        try {
            var json = JsonParser.parseString(corps).getAsJsonObject();
            var resultat = new ResultatBuild(
                champ(json, "commit", JsonPrimitive::isString).getAsString(),
                champ(json, "buildNumber", JsonPrimitive::isNumber).getAsInt(),
                champ(json, "passed", JsonPrimitive::isBoolean).getAsBoolean());
            if (resultat.buildNumber() != buildDemande) {
                throw new IOException("Build " + buildDemande + " demandé, build "
                    + resultat.buildNumber() + " reçu");
            }
            return resultat;
        } catch (JsonParseException | IllegalStateException | IllegalArgumentException erreur) {
            throw new IOException("Réponse invalide : " + erreur.getMessage(), erreur);
        }
    }

    /** Un champ absent est une erreur : il ne doit jamais devenir un build en échec ou réussi par défaut. */
    private static JsonPrimitive champ(JsonObject json, String nom, Predicate<JsonPrimitive> type)
        throws IOException {
        var valeur = json.get(nom);
        if (valeur == null || !valeur.isJsonPrimitive() || !type.test(valeur.getAsJsonPrimitive())) {
            throw new IOException("Réponse invalide : champ " + nom + " absent ou de mauvais type");
        }
        return valeur.getAsJsonPrimitive();
    }
}
