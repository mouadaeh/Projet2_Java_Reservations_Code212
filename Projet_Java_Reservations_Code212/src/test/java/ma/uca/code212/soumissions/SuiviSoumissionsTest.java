package ma.uca.code212.soumissions;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SuiviSoumissionsTest {
    private static final String SHA = "2".repeat(40);
    private static final String DIGEST = "sha256:" + "a".repeat(64);

    private final ServiceSoumissions service = new ServiceSoumissions(new DepotSoumissionsMemoire());
    private final ByteArrayOutputStream sortie = new ByteArrayOutputStream();
    private final ByteArrayOutputStream erreurs = new ByteArrayOutputStream();

    @Test
    void lesCommandesDeroulentLeParcoursJusquAuLabel() {
        assertEquals(0, lancer("soumettre", "p", "V2", SHA));
        assertEquals(0, lancer("resultat", "p", "V2", SHA, "2", "reussi"));
        assertEquals(0, lancer("autoriser", "p", "V2", DIGEST));
        assertEquals(0, lancer("recette", "p", "V2", DIGEST, "sain"));
        assertEquals(0, lancer("label", "p", "V2", "Product Label"));
        sortie.reset();
        assertEquals(0, lancer("lister", "p"));
        assertEquals("p V2 READY | commit " + SHA + " | build 2 | digest " + DIGEST
            + " | label Product Label", sortie.toString(StandardCharsets.UTF_8).strip());
    }

    @Test
    void lesEchecsDeBuildEtDeRecetteSontEnregistres() {
        lancer("soumettre", "p", "V1", SHA);
        assertEquals(0, lancer("resultat", "p", "V1", SHA, "1", "echec"));
        assertEquals(Statut.TO_FIX, service.trouver("p", "V1").statut());

        lancer("soumettre", "p", "V3", SHA);
        lancer("resultat", "p", "V3", SHA, "3", "reussi");
        lancer("autoriser", "p", "V3", DIGEST);
        assertEquals(0, lancer("recette", "p", "V3", DIGEST, "echec"));
        assertEquals(Statut.DEPLOY_FAILED, service.trouver("p", "V3").statut());
    }

    @Test
    void unRefusRenvoieUnCodeNonNulEtNeModifieRien() {
        lancer("soumettre", "p", "V2", SHA);
        var avant = service.trouver("p", "V2");
        assertEquals(1, lancer("label", "p", "V2", "Product Label"));
        assertEquals(1, lancer("resultat", "p", "V2", "1".repeat(40), "2", "reussi"));
        assertEquals(1, lancer("resultat", "p", "V2", SHA, "2", "true"));
        assertEquals(1, lancer("resultat", "p", "V2", SHA, "deux", "reussi"));
        assertEquals(1, lancer("autoriser", "p", "V9", DIGEST));
        assertEquals(avant, service.trouver("p", "V2"));
        assertTrue(erreurs.toString(StandardCharsets.UTF_8).contains("Refusé : Label refusé"));
    }

    @Test
    void unMauvaisUsageAfficheLAide() {
        assertEquals(2, lancer());
        assertEquals(2, lancer("inconnue", "p"));
        assertEquals(2, lancer("soumettre", "p", "V1"));
        assertTrue(erreurs.toString(StandardCharsets.UTF_8).contains("Commandes :"));
    }

    private int lancer(String... args) {
        return SuiviSoumissions.executer(args, service,
            new PrintStream(sortie, true, StandardCharsets.UTF_8),
            new PrintStream(erreurs, true, StandardCharsets.UTF_8));
    }
}
