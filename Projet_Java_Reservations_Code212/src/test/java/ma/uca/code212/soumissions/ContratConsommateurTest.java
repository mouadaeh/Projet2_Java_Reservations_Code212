package ma.uca.code212.soumissions;

import au.com.dius.pact.consumer.MockServer;
import au.com.dius.pact.consumer.dsl.PactDslJsonBody;
import au.com.dius.pact.consumer.dsl.PactDslWithProvider;
import au.com.dius.pact.consumer.junit5.PactConsumerTestExt;
import au.com.dius.pact.consumer.junit5.PactTestFor;
import au.com.dius.pact.core.model.PactSpecVersion;
import au.com.dius.pact.core.model.RequestResponsePact;
import au.com.dius.pact.core.model.annotations.Pact;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Côté consommateur : décrit la réponse attendue et génère le contrat dans contrats/. */
@ExtendWith(PactConsumerTestExt.class)
@PactTestFor(providerName = "resultat-build", pactVersion = PactSpecVersion.V3)
class ContratConsommateurTest {
    private static final String SHA = "2".repeat(40);

    @Pact(consumer = "suivi-soumissions", provider = "resultat-build")
    RequestResponsePact resultatDuBuild2(PactDslWithProvider contrat) {
        return contrat
            .given("le build 2 est terminé")
            .uponReceiving("la lecture du résultat du build 2")
            .path("/builds/2").method("GET")
            .willRespondWith()
            .status(200)
            .headers(Map.of("Content-Type", "application/json"))
            .body(new PactDslJsonBody()
                .stringMatcher("commit", "[0-9a-f]{40}", SHA)
                .integerType("buildNumber", 2)
                .booleanType("passed", true))
            .toPact();
    }

    @Test
    @PactTestFor(pactMethod = "resultatDuBuild2")
    void lAdaptateurLitLeResultatPrevuParLeContrat(MockServer fournisseurSimule) {
        assertEquals(new ResultatBuild(SHA, 2, true),
            new ClientResultatBuild(fournisseurSimule.getUrl()).lire(2));
    }
}
