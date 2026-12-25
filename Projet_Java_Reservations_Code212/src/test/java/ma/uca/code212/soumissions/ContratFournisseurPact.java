package ma.uca.code212.soumissions;

import au.com.dius.pact.provider.junit5.HttpTestTarget;
import au.com.dius.pact.provider.junit5.PactVerificationContext;
import au.com.dius.pact.provider.junit5.PactVerificationInvocationContextProvider;
import au.com.dius.pact.provider.junitsupport.Provider;
import au.com.dius.pact.provider.junitsupport.State;
import au.com.dius.pact.provider.junitsupport.loader.PactFolder;
import java.io.IOException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.TestTemplate;
import org.junit.jupiter.api.extension.ExtendWith;

/** Côté fournisseur : rejoue le contrat. Lancé par l'étape « Contrat Pact », pas par verify. */
@Provider("resultat-build")
@PactFolder("contrats")
class ContratFournisseurPact {
    private FournisseurResultatBuild fournisseur;

    @BeforeEach
    void demarrer(PactVerificationContext contexte) throws IOException {
        fournisseur = new FournisseurResultatBuild();
        contexte.setTarget(new HttpTestTarget("localhost", fournisseur.port()));
    }

    @AfterEach
    void arreter() {
        fournisseur.close();
    }

    @State("le build 2 est terminé")
    void leBuild2EstTermine() {
        fournisseur.publier(new ResultatBuild("2".repeat(40), 2, true));
    }

    @TestTemplate
    @ExtendWith(PactVerificationInvocationContextProvider.class)
    void leFournisseurRespecteLeContrat(PactVerificationContext contexte) {
        contexte.verifyInteraction();
    }
}
