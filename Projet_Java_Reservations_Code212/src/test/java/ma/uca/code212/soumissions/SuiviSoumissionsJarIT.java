package ma.uca.code212.soumissions;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.junit.jupiter.api.Assertions.*;

/** Lance le JAR livré, seul dans le classpath : il doit contenir toutes ses dépendances. */
@Testcontainers
class SuiviSoumissionsJarIT {
    private static final String SHA = "1".repeat(40);

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17");

    @TempDir
    private Path dossier;

    @Test
    void leJarEnregistreUneSoumissionRelueParUnAutreProcessus() throws Exception {
        lancer(0, "soumettre", "p", "V1", SHA);
        lancer(0, "resultat", "p", "V1", SHA, "1", "echec");
        lancer(1, "soumettre", "p", "V1", SHA);
        var liste = lancer(0, "lister", "p");
        assertTrue(liste.contains("p V1 TO_FIX | commit " + SHA + " | build 1"), liste);
    }

    private String lancer(int codeAttendu, String... args) throws IOException, InterruptedException {
        var commande = new ArrayList<>(List.of(
            Path.of(System.getProperty("java.home"), "bin", "java").toString(),
            "-cp", System.getProperty("jar.application"), SuiviSoumissions.class.getName()));
        commande.addAll(List.of(args));

        var journal = dossier.resolve("sortie.txt");
        var constructeur = new ProcessBuilder(commande)
            .redirectErrorStream(true).redirectOutput(journal.toFile());
        constructeur.environment().put("SUIVI_DB_URL", POSTGRES.getJdbcUrl());
        constructeur.environment().put("SUIVI_DB_USER", POSTGRES.getUsername());
        constructeur.environment().put("SUIVI_DB_PASSWORD", POSTGRES.getPassword());
        var processus = constructeur.start();
        if (!processus.waitFor(60, TimeUnit.SECONDS)) {
            processus.destroyForcibly();
            fail("Commande trop longue : " + String.join(" ", args));
        }
        var texte = new String(Files.readAllBytes(journal), StandardCharsets.ISO_8859_1);
        assertEquals(codeAttendu, processus.exitValue(), texte);
        return texte;
    }
}
