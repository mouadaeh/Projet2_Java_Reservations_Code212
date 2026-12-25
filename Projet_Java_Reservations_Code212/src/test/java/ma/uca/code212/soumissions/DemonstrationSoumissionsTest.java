package ma.uca.code212.soumissions;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DemonstrationSoumissionsTest {
    @Test
    void v1EstACorrigerEtV2RecoitLeLabel() {
        var texte = new ByteArrayOutputStream();
        var service = DemonstrationSoumissions.derouler(
            new PrintStream(texte, true, StandardCharsets.UTF_8));

        assertEquals(Statut.TO_FIX, service.trouver("reservations-code212", "V1").statut());
        var v2 = service.trouver("reservations-code212", "V2");
        assertEquals(Statut.READY, v2.statut());
        assertEquals("Product Label", v2.label());
        assertTrue(texte.toString(StandardCharsets.UTF_8).contains("label trop tôt -> Label refusé"));
    }
}
