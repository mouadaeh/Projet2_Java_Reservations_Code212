package ma.uca.code212.soumissions;

import java.io.PrintStream;

/** Démonstration V1/V2 en mémoire. Les SHA, builds et digests sont fictifs. */
public final class DemonstrationSoumissions {
    private static final String PROJET = "reservations-code212";

    private DemonstrationSoumissions() {}

    public static void main(String[] args) {
        derouler(System.out);
    }

    static ServiceSoumissions derouler(PrintStream sortie) {
        var service = new ServiceSoumissions(new DepotSoumissionsMemoire());
        var shaV1 = "1".repeat(40);
        var shaV2 = "2".repeat(40);
        var digestV2 = "sha256:" + "a".repeat(64);

        sortie.println("Démonstration en mémoire, données fictives");
        afficher(sortie, "Équipe : soumet V1", service.soumettre(PROJET, "V1", shaV1));
        afficher(sortie, "Jenkins : build 1 en échec",
            service.enregistrerResultat(PROJET, "V1", new ResultatBuild(shaV1, 1, false)));

        afficher(sortie, "Équipe : soumet V2", service.soumettre(PROJET, "V2", shaV2));
        afficher(sortie, "Jenkins : build 2 réussi",
            service.enregistrerResultat(PROJET, "V2", new ResultatBuild(shaV2, 2, true)));
        try {
            service.attribuerLabel(PROJET, "V2", "Product Label");
        } catch (IllegalStateException refus) {
            sortie.println("Validateur : label trop tôt -> " + refus.getMessage());
        }
        afficher(sortie, "Encadrant : approuve l'image", service.autoriser(PROJET, "V2", digestV2));
        afficher(sortie, "Recette : digest et santé vérifiés",
            service.enregistrerRecette(PROJET, "V2", digestV2, true));
        afficher(sortie, "Validateur : attribue le label",
            service.attribuerLabel(PROJET, "V2", "Product Label"));
        return service;
    }

    private static void afficher(PrintStream sortie, String action, Soumission soumission) {
        sortie.println(action + " -> " + soumission.revision() + " " + soumission.statut()
            + " | commit " + soumission.sha().substring(0, 7)
            + " | build " + valeur(soumission.build())
            + " | digest " + valeur(soumission.digest())
            + " | label " + valeur(soumission.label()));
    }

    private static String valeur(Object champ) {
        return champ == null ? "-" : champ.toString();
    }
}
