package ma.uca.code212.soumissions;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Version d'un projet liée à un commit précis. L'objet est immuable : chaque action
 * renvoie une nouvelle valeur, ou lève IllegalStateException si elle est interdite.
 *
 * @param build  numéro du build Jenkins, null tant qu'aucun résultat n'est reçu
 * @param digest digest de l'image approuvée, null avant l'autorisation
 * @param label  Product Label, null tant qu'il n'est pas attribué
 */
public record Soumission(String projet, String revision, String sha, Statut statut,
                         Integer build, String digest, String label) {
    private static final Pattern FORMAT_SHA = Pattern.compile("[0-9a-f]{40}");
    private static final Pattern FORMAT_DIGEST = Pattern.compile("sha256:[0-9a-f]{64}");

    public Soumission {
        exigerTexte(projet, "Projet obligatoire");
        exigerTexte(revision, "Révision obligatoire");
        validerSha(sha);
        Objects.requireNonNull(statut, "Statut obligatoire");
        if (digest != null) {
            validerDigest(digest);
        }
    }

    public static Soumission nouvelle(String projet, String revision, String sha) {
        return new Soumission(projet, revision, sha, Statut.VERIFYING, null, null, null);
    }

    /** Jenkins : VERIFYING vers VERIFIED ou TO_FIX. Le même résultat reçu deux fois est sans effet. */
    public Soumission avecResultat(ResultatBuild resultat) {
        if (!sha.equals(resultat.commit())) {
            throw new IllegalStateException("Le build concerne un autre commit : " + resultat.commit());
        }
        if (estDejaEnregistre(resultat)) {
            return this;
        }
        var suivant = resultat.passed() ? Statut.VERIFIED : Statut.TO_FIX;
        exigerTransition(suivant);
        return new Soumission(projet, revision, sha, suivant, resultat.buildNumber(), digest, label);
    }

    /** Encadrant : VERIFIED vers DEPLOYING, en conservant le digest approuvé. */
    public Soumission autoriser(String digestApprouve) {
        validerDigest(digestApprouve);
        exigerTransition(Statut.DEPLOYING);
        return new Soumission(projet, revision, sha, Statut.DEPLOYING, build, digestApprouve, label);
    }

    /** Recette : DEPLOYING vers READY ou DEPLOY_FAILED, pour l'image approuvée uniquement. */
    public Soumission avecRecette(String digestObserve, boolean sain) {
        validerDigest(digestObserve);
        var suivant = sain ? Statut.READY : Statut.DEPLOY_FAILED;
        exigerTransition(suivant);
        if (!digestObserve.equals(digest)) {
            throw new IllegalStateException("L'image observée n'est pas l'image approuvée");
        }
        return new Soumission(projet, revision, sha, suivant, build, digest, label);
    }

    /** Validateur de démo : uniquement en READY, une seule fois. */
    public Soumission attribuerLabel(String nouveauLabel) {
        exigerTexte(nouveauLabel, "Label obligatoire");
        if (statut != Statut.READY) {
            throw new IllegalStateException("Label refusé : la soumission est " + statut);
        }
        if (label != null) {
            throw new IllegalStateException("Label déjà attribué : " + label);
        }
        return new Soumission(projet, revision, sha, statut, build, digest, nouveauLabel);
    }

    static String validerSha(String sha) {
        if (sha == null || !FORMAT_SHA.matcher(sha).matches()) {
            throw new IllegalArgumentException("SHA de commit complet attendu (40 caractères hexadécimaux)");
        }
        return sha;
    }

    private static void validerDigest(String digest) {
        if (digest == null || !FORMAT_DIGEST.matcher(digest).matches()) {
            throw new IllegalArgumentException("Digest attendu au format sha256:<64 caractères hexadécimaux>");
        }
    }

    private static void exigerTexte(String valeur, String message) {
        if (valeur == null || valeur.isBlank()) {
            throw new IllegalArgumentException(message);
        }
    }

    private boolean estDejaEnregistre(ResultatBuild resultat) {
        return build != null
            && build == resultat.buildNumber()
            && resultat.passed() == (statut != Statut.TO_FIX);
    }

    private void exigerTransition(Statut suivant) {
        if (!statut.peutPasserA(suivant)) {
            throw new IllegalStateException("Transition interdite : " + statut + " vers " + suivant);
        }
    }
}
