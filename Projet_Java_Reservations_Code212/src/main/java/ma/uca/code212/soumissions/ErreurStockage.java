package ma.uca.code212.soumissions;

import java.sql.SQLException;

/** Panne technique de la base, à ne pas confondre avec le refus d'une règle métier. */
public final class ErreurStockage extends RuntimeException {
    private static final long serialVersionUID = 1L;

    ErreurStockage(SQLException cause) {
        super("Erreur PostgreSQL : " + cause.getMessage(), cause);
    }
}
