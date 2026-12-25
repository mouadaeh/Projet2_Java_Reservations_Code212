package ma.uca.code212.soumissions;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Petit fournisseur HTTP de test : il simule le service qui publie les résultats de Jenkins. */
final class FournisseurResultatBuild implements AutoCloseable {
    private final Map<String, ResultatBuild> resultats = new ConcurrentHashMap<>();
    private final HttpServer serveur;

    FournisseurResultatBuild() throws IOException {
        serveur = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        serveur.createContext("/builds/", echange -> {
            try (echange) {
                var resultat = resultats.get(echange.getRequestURI().getPath());
                if (resultat == null) {
                    echange.sendResponseHeaders(404, -1);
                    return;
                }
                var corps = versJson(resultat).getBytes(StandardCharsets.UTF_8);
                echange.getResponseHeaders().set("Content-Type", "application/json");
                echange.sendResponseHeaders(200, corps.length);
                echange.getResponseBody().write(corps);
            }
        });
        serveur.start();
    }

    void publier(ResultatBuild resultat) {
        resultats.put("/builds/" + resultat.buildNumber(), resultat);
    }

    int port() {
        return serveur.getAddress().getPort();
    }

    private static String versJson(ResultatBuild resultat) {
        return "{"
            + "\"commit\":\"" + resultat.commit() + "\","
            + "\"buildNumber\":" + resultat.buildNumber() + ","
            + "\"passed\":" + resultat.passed()
            + "}";
    }

    @Override
    public void close() {
        serveur.stop(0);
    }
}
