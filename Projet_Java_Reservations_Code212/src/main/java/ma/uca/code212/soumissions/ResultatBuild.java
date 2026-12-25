package ma.uca.code212.soumissions;

/** Résultat publié par Jenkins : le commit construit, le numéro du build et le verdict. */
public record ResultatBuild(String commit, int buildNumber, boolean passed) {
    public ResultatBuild {
        commit = Soumission.validerSha(commit);
        if (buildNumber <= 0) {
            throw new IllegalArgumentException("Numéro de build invalide");
        }
    }
}
