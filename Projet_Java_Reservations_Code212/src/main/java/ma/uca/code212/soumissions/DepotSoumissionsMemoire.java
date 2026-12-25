package ma.uca.code212.soumissions;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class DepotSoumissionsMemoire implements DepotSoumissions {
    private record Cle(String projet, String revision) {}

    private final Map<Cle, Soumission> soumissions = new LinkedHashMap<>();

    @Override
    public synchronized void ajouter(Soumission soumission) {
        if (soumissions.putIfAbsent(cle(soumission), soumission) != null) {
            throw new IllegalStateException("Révision déjà soumise : " + soumission.revision());
        }
    }

    @Override
    public synchronized void mettreAJour(Soumission soumission) {
        if (soumissions.replace(cle(soumission), soumission) == null) {
            throw new IllegalStateException("Révision inconnue : " + soumission.revision());
        }
    }

    @Override
    public synchronized Optional<Soumission> trouver(String projet, String revision) {
        return Optional.ofNullable(soumissions.get(new Cle(projet, revision)));
    }

    @Override
    public synchronized List<Soumission> lister(String projet) {
        return soumissions.values().stream()
            .filter(soumission -> soumission.projet().equals(projet))
            .toList();
    }

    private static Cle cle(Soumission soumission) {
        return new Cle(soumission.projet(), soumission.revision());
    }
}
