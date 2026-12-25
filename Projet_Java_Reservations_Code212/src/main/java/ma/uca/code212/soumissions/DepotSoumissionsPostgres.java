package ma.uca.code212.soumissions;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;

/** Soumissions conservées dans PostgreSQL. Le schéma est décrit dans db/migration. */
public final class DepotSoumissionsPostgres implements DepotSoumissions {
    private static final String DOUBLON = "23505"; // unique_violation
    private static final String COLONNES = "projet, revision, sha, statut, build, digest, label";

    private final DataSource source;

    private DepotSoumissionsPostgres(DataSource source) {
        this.source = source;
    }

    /** Applique les migrations manquantes, puis ouvre le dépôt. Une migration défectueuse lève une exception. */
    public static DepotSoumissionsPostgres ouvrir(DataSource source) {
        Objects.requireNonNull(source, "Source de données obligatoire");
        Flyway.configure().dataSource(source).locations("classpath:db/migration").load().migrate();
        return new DepotSoumissionsPostgres(source);
    }

    @Override
    public void ajouter(Soumission soumission) {
        var sql = "INSERT INTO soumission (" + COLONNES + ") VALUES (?, ?, ?, ?, ?, ?, ?)";
        try (var connexion = source.getConnection(); var requete = connexion.prepareStatement(sql)) {
            requete.setString(1, soumission.projet());
            requete.setString(2, soumission.revision());
            requete.setString(3, soumission.sha());
            requete.setString(4, soumission.statut().name());
            requete.setObject(5, soumission.build(), Types.INTEGER);
            requete.setString(6, soumission.digest());
            requete.setString(7, soumission.label());
            requete.executeUpdate();
        } catch (SQLException erreur) {
            if (DOUBLON.equals(erreur.getSQLState())) {
                throw new IllegalStateException("Révision déjà soumise : " + soumission.revision(), erreur);
            }
            throw new ErreurStockage(erreur);
        }
    }

    /** Le SHA n'est jamais réécrit : une révision reste liée au commit de sa soumission. */
    @Override
    public void mettreAJour(Soumission soumission) {
        var sql = "UPDATE soumission SET statut = ?, build = ?, digest = ?, label = ? "
            + "WHERE projet = ? AND revision = ? AND sha = ?";
        try (var connexion = source.getConnection(); var requete = connexion.prepareStatement(sql)) {
            requete.setString(1, soumission.statut().name());
            requete.setObject(2, soumission.build(), Types.INTEGER);
            requete.setString(3, soumission.digest());
            requete.setString(4, soumission.label());
            requete.setString(5, soumission.projet());
            requete.setString(6, soumission.revision());
            requete.setString(7, soumission.sha());
            if (requete.executeUpdate() == 0) {
                throw new IllegalStateException("Révision inconnue pour ce commit : " + soumission.revision());
            }
        } catch (SQLException erreur) {
            throw new ErreurStockage(erreur);
        }
    }

    @Override
    public Optional<Soumission> trouver(String projet, String revision) {
        return lire("WHERE projet = ? AND revision = ?", projet, revision).stream().findFirst();
    }

    @Override
    public List<Soumission> lister(String projet) {
        return lire("WHERE projet = ? ORDER BY id", projet);
    }

    private List<Soumission> lire(String condition, String... parametres) {
        var sql = "SELECT " + COLONNES + " FROM soumission " + condition;
        try (var connexion = source.getConnection(); var requete = connexion.prepareStatement(sql)) {
            for (int i = 0; i < parametres.length; i++) {
                requete.setString(i + 1, parametres[i]);
            }
            try (var lignes = requete.executeQuery()) {
                var soumissions = new ArrayList<Soumission>();
                while (lignes.next()) {
                    soumissions.add(versSoumission(lignes));
                }
                return List.copyOf(soumissions);
            }
        } catch (SQLException erreur) {
            throw new ErreurStockage(erreur);
        }
    }

    private static Soumission versSoumission(ResultSet ligne) throws SQLException {
        return new Soumission(
            ligne.getString("projet"),
            ligne.getString("revision"),
            ligne.getString("sha"),
            Statut.valueOf(ligne.getString("statut")),
            ligne.getObject("build", Integer.class),
            ligne.getString("digest"),
            ligne.getString("label"));
    }
}
