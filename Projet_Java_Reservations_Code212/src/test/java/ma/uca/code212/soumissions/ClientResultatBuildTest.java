package ma.uca.code212.soumissions;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Test métier, indépendant du contrat Pact : ce que l'application fait des réponses reçues. */
class ClientResultatBuildTest {
    private static final String SHA_1 = "1".repeat(40);
    private static final String SHA_2 = "2".repeat(40);

    private HttpServer serveur;
    private ClientResultatBuild client;
    private volatile int statut = 200;
    private volatile String corps;

    @BeforeEach
    void demarrer() throws IOException {
        serveur = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        serveur.createContext("/builds/2", echange -> {
            try (echange) {
                var donnees = corps.getBytes(StandardCharsets.UTF_8);
                echange.sendResponseHeaders(statut, donnees.length);
                echange.getResponseBody().write(donnees);
            }
        });
        serveur.start();
        client = new ClientResultatBuild("http://localhost:" + serveur.getAddress().getPort());
    }

    @AfterEach
    void arreter() {
        serveur.stop(0);
    }

    @Test
    void unShaDifferentDeCeluiDeLaSoumissionEstRefuse() {
        var service = new ServiceSoumissions(new DepotSoumissionsMemoire());
        var v2 = service.soumettre("p", "V2", SHA_2);
        corps = json(SHA_1);
        var resultat = client.lire(2);
        assertThrows(IllegalStateException.class, () -> service.enregistrerResultat("p", "V2", resultat));
        assertEquals(v2, service.trouver("p", "V2"));

        corps = json(SHA_2);
        assertEquals(Statut.VERIFIED, service.enregistrerResultat("p", "V2", client.lire(2)).statut());
    }

    @Test
    void unChampAbsentOuInvalideEstRefuse() {
        refuse("champ commit", "{\"buildNumber\":2,\"passed\":true}");
        refuse("champ buildNumber", "{\"commit\":\"" + SHA_2 + "\",\"passed\":true}");
        refuse("champ passed", "{\"commit\":\"" + SHA_2 + "\",\"buildNumber\":2}");
        refuse("champ passed", "{\"commit\":\"" + SHA_2 + "\",\"buildNumber\":2,\"passed\":\"true\"}");
        refuse("SHA de commit", json("27c6338"));
        refuse("Réponse invalide", "[]");
        refuse("Réponse invalide", "{");
    }

    @Test
    void unAutreBuildOuUneErreurHttpEstRefuse() {
        refuse("build 3 reçu", "{\"commit\":\"" + SHA_2 + "\",\"buildNumber\":3,\"passed\":true}");
        statut = 500;
        refuse("Statut HTTP 500", json(SHA_2));
    }

    private void refuse(String messageAttendu, String reponse) {
        corps = reponse;
        var erreur = assertThrows(UncheckedIOException.class, () -> client.lire(2));
        assertTrue(erreur.getMessage().contains(messageAttendu), erreur.getMessage());
    }

    private static String json(String sha) {
        return "{\"commit\":\"" + sha + "\",\"buildNumber\":2,\"passed\":true}";
    }
}
