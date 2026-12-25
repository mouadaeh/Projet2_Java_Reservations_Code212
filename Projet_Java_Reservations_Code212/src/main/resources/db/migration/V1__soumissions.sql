-- Une ligne par version soumise : V1, V2 et V3 sont conservées séparément.
CREATE TABLE soumission (
    id       BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    projet   TEXTE    NOT NULL,
    revision TEXT    NOT NULL,
    sha      TEXT    NOT NULL,
    statut   TEXT    NOT NULL,
    build    INTEGER,
    digest   TEXT,
    label    TEXT,

    CONSTRAINT soumission_projet_revision_unique UNIQUE (projet, revision),
    CONSTRAINT soumission_sha_format CHECK (sha ~ '^[0-9a-f]{40}$'),
    CONSTRAINT soumission_statut_connu CHECK (statut IN
        ('VERIFYING', 'TO_FIX', 'VERIFIED', 'DEPLOYING', 'READY', 'DEPLOY_FAILED')),
    CONSTRAINT soumission_build_positif CHECK (build > 0),
    CONSTRAINT soumission_digest_format CHECK (digest ~ '^sha256:[0-9a-f]{64}$'),
    -- Seule l'attente du résultat se fait sans numéro de build.
    CONSTRAINT soumission_build_present CHECK (statut = 'VERIFYING' OR build IS NOT NULL),
    -- À partir du déploiement, le digest approuvé est toujours connu.
    CONSTRAINT soumission_digest_present CHECK
        (statut NOT IN ('DEPLOYING', 'READY', 'DEPLOY_FAILED') OR digest IS NOT NULL),
    CONSTRAINT soumission_label_si_ready CHECK (label IS NULL OR statut = 'READY')
);
