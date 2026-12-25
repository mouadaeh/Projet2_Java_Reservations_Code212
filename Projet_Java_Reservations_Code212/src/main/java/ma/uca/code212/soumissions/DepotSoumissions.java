package ma.uca.code212.soumissions;

import java.util.List;
import java.util.Optional;

/** Stockage des soumissions. Le chantier 01 en fournit une version PostgreSQL. */
public interface DepotSoumissions {
    /** Lève IllegalStateException si le couple projet/révision existe déjà. */
    void ajouter(Soumission soumission);

    /** Remplace la soumission de même projet/révision, qui doit exister. */
    void mettreAJour(Soumission soumission);

    Optional<Soumission> trouver(String projet, String revision);

    /** Soumissions du projet, dans l'ordre d'ajout. */
    List<Soumission> lister(String projet);
}
