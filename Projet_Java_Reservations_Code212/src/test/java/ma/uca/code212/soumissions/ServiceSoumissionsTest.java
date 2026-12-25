package ma.uca.code212.soumissions;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static ma.uca.code212.soumissions.Statut.*;
import static org.junit.jupiter.api.Assertions.*;

class ServiceSoumissionsTest {
    private static final String PROJET = "reservations-code212";
    private static final String SHA_1 = "1".repeat(40);
    private static final String SHA_2 = "2".repeat(40);
    private static final String DIGEST = "sha256:" + "a".repeat(64);
    private static final String AUTRE_DIGEST = "sha256:" + "b".repeat(64);

    private final ServiceSoumissions service = new ServiceSoumissions(new DepotSoumissionsMemoire());

    @Test
    void nouvelleSoumissionEstEnVerification() {
        var v1 = service.soumettre(PROJET, "V1", SHA_1);
        assertEquals(new Soumission(PROJET, "V1", SHA_1, VERIFYING, null, null, null), v1);
        assertEquals(v1, service.trouver(PROJET, "V1"));
    }

    @Test
    void buildEnEchecDemandeUneCorrectionEtV2ResteSeparee() {
        service.soumettre(PROJET, "V1", SHA_1);
        service.enregistrerResultat(PROJET, "V1", new ResultatBuild(SHA_1, 1, false));
        service.soumettre(PROJET, "V2", SHA_2);
        service.enregistrerResultat(PROJET, "V2", new ResultatBuild(SHA_2, 2, true));

        assertEquals(List.of(
            new Soumission(PROJET, "V1", SHA_1, TO_FIX, 1, null, null),
            new Soumission(PROJET, "V2", SHA_2, VERIFIED, 2, null, null)
        ), service.lister(PROJET));
    }

    @Test
    void labelResteLieAuCommitEtAuDigest() {
        deployer("V2", SHA_2);
        service.enregistrerRecette(PROJET, "V2", DIGEST, true);
        service.attribuerLabel(PROJET, "V2", "Product Label");
        assertEquals(new Soumission(PROJET, "V2", SHA_2, READY, 2, DIGEST, "Product Label"),
            service.trouver(PROJET, "V2"));
    }

    @Test
    void recetteEnEchecInterditLeLabel() {
        deployer("V3", SHA_1);
        var v3 = service.enregistrerRecette(PROJET, "V3", DIGEST, false);
        assertEquals(DEPLOY_FAILED, v3.statut());
        refuseSansModifier("V3", () -> service.attribuerLabel(PROJET, "V3", "Product Label"));
    }

    @Test
    void refuseLeBuildDUnAutreCommit() {
        service.soumettre(PROJET, "V1", SHA_1);
        refuseSansModifier("V1", () ->
            service.enregistrerResultat(PROJET, "V1", new ResultatBuild(SHA_2, 1, true)));
    }

    @Test
    void memeResultatRepeteEstSansEffet() {
        deployer("V2", SHA_2);
        var avant = service.trouver(PROJET, "V2");
        assertEquals(avant,
            service.enregistrerResultat(PROJET, "V2", new ResultatBuild(SHA_2, 2, true)));

        service.soumettre(PROJET, "V1", SHA_1);
        var echec = new ResultatBuild(SHA_1, 1, false);
        assertEquals(service.enregistrerResultat(PROJET, "V1", echec),
            service.enregistrerResultat(PROJET, "V1", echec));
    }

    @Test
    void refuseUnResultatContradictoire() {
        service.soumettre(PROJET, "V1", SHA_1);
        service.enregistrerResultat(PROJET, "V1", new ResultatBuild(SHA_1, 1, false));
        refuseSansModifier("V1", () ->
            service.enregistrerResultat(PROJET, "V1", new ResultatBuild(SHA_1, 1, true)));
        refuseSansModifier("V1", () ->
            service.enregistrerResultat(PROJET, "V1", new ResultatBuild(SHA_1, 2, true)));
    }

    @Test
    void refuseUneImageDifferenteDeCelleApprouvee() {
        deployer("V2", SHA_2);
        refuseSansModifier("V2", () ->
            service.enregistrerRecette(PROJET, "V2", AUTRE_DIGEST, true));
    }

    @Test
    void refuseLesActionsTropTot() {
        service.soumettre(PROJET, "V1", SHA_1);
        refuseSansModifier("V1", () -> service.autoriser(PROJET, "V1", DIGEST));
        refuseSansModifier("V1", () -> service.enregistrerRecette(PROJET, "V1", DIGEST, true));
        refuseSansModifier("V1", () -> service.attribuerLabel(PROJET, "V1", "Product Label"));
    }

    @Test
    void refuseDeRemplacerLImageApprouveeOuLeLabel() {
        deployer("V2", SHA_2);
        refuseSansModifier("V2", () -> service.autoriser(PROJET, "V2", AUTRE_DIGEST));
        service.enregistrerRecette(PROJET, "V2", DIGEST, true);
        service.attribuerLabel(PROJET, "V2", "Product Label");
        refuseSansModifier("V2", () -> service.attribuerLabel(PROJET, "V2", "Autre label"));
    }

    @Test
    void uneRevisionEstUniqueDansSonProjet() {
        service.soumettre(PROJET, "V1", SHA_1);
        refuseSansModifier("V1", () -> service.soumettre(PROJET, "V1", SHA_2));
        service.soumettre("autre-projet", "V1", SHA_2);
        assertEquals(1, service.lister(PROJET).size());
    }

    @Test
    void refuseUneSoumissionInconnue() {
        assertThrows(IllegalArgumentException.class, () -> service.trouver(PROJET, "V9"));
        var depot = new DepotSoumissionsMemoire();
        assertThrows(IllegalStateException.class, () ->
            depot.mettreAJour(Soumission.nouvelle(PROJET, "V9", SHA_1)));
    }

    @Test
    void refuseLesDonneesInvalides() {
        assertThrows(IllegalArgumentException.class, () -> service.soumettre(" ", "V1", SHA_1));
        assertThrows(IllegalArgumentException.class, () -> service.soumettre(PROJET, null, SHA_1));
        assertThrows(IllegalArgumentException.class, () -> service.soumettre(PROJET, "V1", "27c6338"));
        assertThrows(IllegalArgumentException.class, () -> new ResultatBuild(null, 1, true));
        assertThrows(IllegalArgumentException.class, () -> new ResultatBuild(SHA_1, 0, true));
        deployer("V2", SHA_2);
        assertThrows(IllegalArgumentException.class, () ->
            service.enregistrerRecette(PROJET, "V2", "latest", true));
    }

    @Test
    void seulesLesTransitionsPrevuesSontPossibles() {
        var attendues = Map.of(
            VERIFYING, Set.of(TO_FIX, VERIFIED),
            TO_FIX, Set.<Statut>of(),
            VERIFIED, Set.of(DEPLOYING),
            DEPLOYING, Set.of(READY, DEPLOY_FAILED),
            READY, Set.<Statut>of(),
            DEPLOY_FAILED, Set.<Statut>of());
        for (var statut : EnumSet.allOf(Statut.class)) {
            assertEquals(attendues.get(statut), statut.suivants(), statut.name());
        }
    }

    private void deployer(String revision, String sha) {
        service.soumettre(PROJET, revision, sha);
        service.enregistrerResultat(PROJET, revision, new ResultatBuild(sha, 2, true));
        service.autoriser(PROJET, revision, DIGEST);
    }

    private void refuseSansModifier(String revision, Runnable action) {
        var avant = service.trouver(PROJET, revision);
        assertThrows(IllegalStateException.class, action::run);
        assertEquals(avant, service.trouver(PROJET, revision));
    }
}
