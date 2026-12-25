package ma.uca.code212.soumissions;

import java.sql.SQLException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static ma.uca.code212.soumissions.Statut.*;
import static org.junit.jupiter.api.Assertions.*;

/** Persistance testée sur un vrai PostgreSQL, créé pour cette classe puis supprimé. */
@Testcontainers
class DepotSoumissionsPostgresIT {
    private static final String PROJET = "reservations-code212";
    private static final String SHA_1 = "1".repeat(40);
    private static final String SHA_2 = "2".repeat(40);
    private static final String DIGEST = "sha256:" + "a".repeat(64);

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17");

    private PGSimpleDataSource source;
    private ServiceSoumissions service;

    /** Passe par les vraies migrations : si l'une est défectueuse, tous les tests échouent. */
    @BeforeEach
    void preparerUneBaseVide() throws SQLException {
        source = new PGSimpleDataSource();
        source.setUrl(POSTGRES.getJdbcUrl());
        source.setUser(POSTGRES.getUsername());
        source.setPassword(POSTGRES.getPassword());
        service = new ServiceSoumissions(DepotSoumissionsPostgres.ouvrir(source));
        executer("TRUNCATE soumission");
    }

    @Test
    void v1EtV2SontConserveesSeparement() {
        service.soumettre(PROJET, "V1", SHA_1);
        service.enregistrerResultat(PROJET, "V1", new ResultatBuild(SHA_1, 1, false));
        service.soumettre(PROJET, "V2", SHA_2);
        service.enregistrerResultat(PROJET, "V2", new ResultatBuild(SHA_2, 2, true));

        assertEquals(List.of(
            new Soumission(PROJET, "V1", SHA_1, TO_FIX, 1, null, null),
            new Soumission(PROJET, "V2", SHA_2, VERIFIED, 2, null, null)
        ), relire().lister(PROJET));
    }

    @Test
    void parcoursCompletEstPersisteAvecLeDigestEtLeLabel() {
        service.soumettre(PROJET, "V2", SHA_2);
        service.enregistrerResultat(PROJET, "V2", new ResultatBuild(SHA_2, 2, true));
        service.autoriser(PROJET, "V2", DIGEST);
        service.enregistrerRecette(PROJET, "V2", DIGEST, true);
        service.attribuerLabel(PROJET, "V2", "Product Label");

        assertEquals(new Soumission(PROJET, "V2", SHA_2, READY, 2, DIGEST, "Product Label"),
            relire().trouver(PROJET, "V2"));
    }

    @Test
    void doublonProjetRevisionEstRefuse() {
        var v1 = service.soumettre(PROJET, "V1", SHA_1);
        assertThrows(IllegalStateException.class, () -> service.soumettre(PROJET, "V1", SHA_2));
        assertEquals(List.of(v1), relire().lister(PROJET));

        service.soumettre("autre-projet", "V1", SHA_2);
        assertEquals(1, relire().lister("autre-projet").size());
    }

    @Test
    void buildDUnAutreShaEstRefuseEtLaLigneResteInchangee() {
        var v1 = service.soumettre(PROJET, "V1", SHA_1);
        assertThrows(IllegalStateException.class, () ->
            service.enregistrerResultat(PROJET, "V1", new ResultatBuild(SHA_2, 1, true)));
        assertEquals(v1, relire().trouver(PROJET, "V1"));
    }

    @Test
    void memeResultatRecuDeuxFoisEstSansEffet() {
        service.soumettre(PROJET, "V2", SHA_2);
        var resultat = new ResultatBuild(SHA_2, 2, true);
        var premier = service.enregistrerResultat(PROJET, "V2", resultat);
        // Second envoi après relecture de la base, comme si le programme avait redémarré.
        assertEquals(premier, relire().enregistrerResultat(PROJET, "V2", resultat));
        assertEquals(List.of(premier), relire().lister(PROJET));
    }

    @Test
    void leShaDUneRevisionNEstJamaisReecrit() {
        var v1 = service.soumettre(PROJET, "V1", SHA_1);
        var depot = DepotSoumissionsPostgres.ouvrir(source);
        assertThrows(IllegalStateException.class, () ->
            depot.mettreAJour(Soumission.nouvelle(PROJET, "V1", SHA_2)));
        assertEquals(v1, relire().trouver(PROJET, "V1"));
    }

    @Test
    void laBaseRefuseUnLabelHorsDeReady() {
        service.soumettre(PROJET, "V1", SHA_1);
        var refus = assertThrows(SQLException.class, () ->
            executer("UPDATE soumission SET label = 'Product Label' WHERE revision = 'V1'"));
        assertTrue(refus.getMessage().contains("soumission_label_si_ready"), refus.getMessage());
    }

    /** Nouveau service sur la même base : ce qu'il lit vient donc de PostgreSQL. */
    private ServiceSoumissions relire() {
        return new ServiceSoumissions(DepotSoumissionsPostgres.ouvrir(source));
    }

    private void executer(String sql) throws SQLException {
        try (var connexion = source.getConnection(); var requete = connexion.createStatement()) {
            requete.execute(sql);
        }
    }
}
