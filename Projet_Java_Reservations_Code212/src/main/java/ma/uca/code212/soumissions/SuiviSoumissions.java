package ma.uca.code212.soumissions;

import java.io.PrintStream;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.flywaydb.core.api.FlywayException;
import org.postgresql.ds.PGSimpleDataSource;

/** Commande de suivi : enregistre dans PostgreSQL les vraies versions du projet. */
public final class SuiviSoumissions {
    static final int SUCCES = 0;
    static final int REFUS = 1;
    static final int MAUVAIS_USAGE = 2;
    static final int PANNE = 3;

    private static final String AIDE = """
        Commandes :
          soumettre <projet> <révision> <sha>
          resultat  <projet> <révision> <sha> <numéro de build> <reussi|echec>
          autoriser <projet> <révision> <digest>
          recette   <projet> <révision> <digest observé> <sain|echec>
          label     <projet> <révision> <label>
          lister    <projet>
        Connexion : variables SUIVI_DB_URL, SUIVI_DB_USER et SUIVI_DB_PASSWORD.
        """;

    // Référence conservée : sinon le réglage du journal pourrait être perdu.
    private static final Logger JOURNAL_FLYWAY = Logger.getLogger("org.flywaydb");

    private SuiviSoumissions() {}

    public static void main(String[] args) {
        JOURNAL_FLYWAY.setLevel(Level.WARNING);
        System.exit(lancer(args, System.getenv()));
    }

    private static int lancer(String[] args, Map<String, String> environnement) {
        if (!usageCorrect(args)) {
            System.err.print(AIDE);
            return MAUVAIS_USAGE;
        }
        try {
            var source = new PGSimpleDataSource();
            source.setUrl(variable(environnement, "SUIVI_DB_URL"));
            source.setUser(variable(environnement, "SUIVI_DB_USER"));
            source.setPassword(variable(environnement, "SUIVI_DB_PASSWORD"));
            var service = new ServiceSoumissions(DepotSoumissionsPostgres.ouvrir(source));
            return executer(args, service, System.out, System.err);
        } catch (IllegalArgumentException erreur) {
            System.err.println("Configuration : " + erreur.getMessage());
            return MAUVAIS_USAGE;
        } catch (FlywayException | ErreurStockage erreur) {
            System.err.println("Panne : " + erreur.getMessage());
            return PANNE;
        }
    }

    /** Un refus métier renvoie un code non nul, ce qui arrête aussi une étape Jenkins. */
    static int executer(String[] args, ServiceSoumissions service, PrintStream sortie, PrintStream erreurs) {
        if (!usageCorrect(args)) {
            erreurs.print(AIDE);
            return MAUVAIS_USAGE;
        }
        try {
            if (args[0].equals("lister")) {
                service.lister(args[1]).forEach(soumission -> sortie.println(decrire(soumission)));
            } else {
                sortie.println(decrire(modifier(args, service)));
            }
            return SUCCES;
        } catch (IllegalStateException | IllegalArgumentException refus) {
            erreurs.println("Refusé : " + refus.getMessage());
            return REFUS;
        }
    }

    private static Soumission modifier(String[] args, ServiceSoumissions service) {
        var projet = args[1];
        var revision = args[2];
        return switch (args[0]) {
            case "soumettre" -> service.soumettre(projet, revision, args[3]);
            case "resultat" -> service.enregistrerResultat(projet, revision,
                new ResultatBuild(args[3], numero(args[4]), choix(args[5], "reussi", "echec")));
            case "autoriser" -> service.autoriser(projet, revision, args[3]);
            case "recette" -> service.enregistrerRecette(projet, revision, args[3],
                choix(args[4], "sain", "echec"));
            case "label" -> service.attribuerLabel(projet, revision, args[3]);
            default -> throw new IllegalArgumentException("Commande inconnue : " + args[0]);
        };
    }

    private static boolean usageCorrect(String[] args) {
        if (args.length == 0) {
            return false;
        }
        return switch (args[0]) {
            case "lister" -> args.length == 2;
            case "soumettre", "autoriser", "label" -> args.length == 4;
            case "recette" -> args.length == 5;
            case "resultat" -> args.length == 6;
            default -> false;
        };
    }

    /** Toute autre valeur est refusée : une faute de frappe ne doit pas passer pour un échec ou un succès. */
    private static boolean choix(String valeur, String oui, String non) {
        if (valeur.equals(oui)) {
            return true;
        }
        if (valeur.equals(non)) {
            return false;
        }
        throw new IllegalArgumentException("Valeur attendue : " + oui + " ou " + non);
    }

    private static int numero(String valeur) {
        try {
            return Integer.parseInt(valeur);
        } catch (NumberFormatException erreur) {
            throw new IllegalArgumentException("Numéro de build invalide : " + valeur, erreur);
        }
    }

    private static String variable(Map<String, String> environnement, String nom) {
        var valeur = environnement.get(nom);
        if (valeur == null || valeur.isBlank()) {
            throw new IllegalArgumentException("variable " + nom + " absente");
        }
        return valeur;
    }

    private static String decrire(Soumission soumission) {
        return soumission.projet() + " " + soumission.revision() + " " + soumission.statut()
            + " | commit " + soumission.sha()
            + " | build " + valeur(soumission.build())
            + " | digest " + valeur(soumission.digest())
            + " | label " + valeur(soumission.label());
    }

    private static String valeur(Object champ) {
        return champ == null ? "-" : champ.toString();
    }
}
