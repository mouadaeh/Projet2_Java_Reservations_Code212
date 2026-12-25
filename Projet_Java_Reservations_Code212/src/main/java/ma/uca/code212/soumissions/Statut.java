package ma.uca.code212.soumissions;

import java.util.Set;

/** États d'une soumission. Les transitions absentes de cette table sont interdites. */
public enum Statut {
    VERIFYING, TO_FIX, VERIFIED, DEPLOYING, READY, DEPLOY_FAILED;

    public Set<Statut> suivants() {
        return switch (this) {
            case VERIFYING -> Set.of(TO_FIX, VERIFIED);
            case VERIFIED -> Set.of(DEPLOYING);
            case DEPLOYING -> Set.of(READY, DEPLOY_FAILED);
            // États finaux : pour corriger, l'équipe soumet une nouvelle révision.
            case TO_FIX, READY, DEPLOY_FAILED -> Set.of();
        };
    }

    public boolean peutPasserA(Statut suivant) {
        return suivants().contains(suivant);
    }
}
