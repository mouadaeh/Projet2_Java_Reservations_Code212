package ma.uca.code212.soumissions;

import java.util.List;
import java.util.Objects;
import java.util.function.UnaryOperator;

/** Parcours d'une version, du commit au Product Label. Les règles sont dans Soumission. */
public final class ServiceSoumissions {
    private final DepotSoumissions depot;

    public ServiceSoumissions(DepotSoumissions depot) {
        this.depot = Objects.requireNonNull(depot, "Dépôt obligatoire");
    }

    public synchronized Soumission soumettre(String projet, String revision, String sha) {
        var soumission = Soumission.nouvelle(projet, revision, sha);
        depot.ajouter(soumission);
        return soumission;
    }

    public Soumission enregistrerResultat(String projet, String revision, ResultatBuild resultat) {
        return modifier(projet, revision, soumission -> soumission.avecResultat(resultat));
    }

    public Soumission autoriser(String projet, String revision, String digest) {
        return modifier(projet, revision, soumission -> soumission.autoriser(digest));
    }

    public Soumission enregistrerRecette(String projet, String revision,
                                         String digestObserve, boolean sain) {
        return modifier(projet, revision, soumission -> soumission.avecRecette(digestObserve, sain));
    }

    public Soumission attribuerLabel(String projet, String revision, String label) {
        return modifier(projet, revision, soumission -> soumission.attribuerLabel(label));
    }

    public Soumission trouver(String projet, String revision) {
        return depot.trouver(projet, revision).orElseThrow(() ->
            new IllegalArgumentException("Soumission inconnue : " + projet + " " + revision));
    }

    public List<Soumission> lister(String projet) {
        return depot.lister(projet);
    }

    private synchronized Soumission modifier(String projet, String revision,
                                             UnaryOperator<Soumission> action) {
        var avant = trouver(projet, revision);
        var apres = action.apply(avant);
        if (!apres.equals(avant)) {
            depot.mettreAJour(apres);
        }
        return apres;
    }
}
