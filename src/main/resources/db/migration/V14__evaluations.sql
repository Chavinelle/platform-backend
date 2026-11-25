-- Phase 7.1 : grilles d'évaluation et évaluations structurées (M8)

-- Grille réutilisable d'une entreprise (ex. « Grille standard », « Profil technique »)
CREATE TABLE evaluation_templates (
    id               BIGSERIAL PRIMARY KEY,
    company_id       BIGINT NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    name             VARCHAR(100) NOT NULL,
    description      TEXT,
    default_template BOOLEAN NOT NULL DEFAULT FALSE,
    archived         BOOLEAN NOT NULL DEFAULT FALSE,   -- une grille déjà utilisée est archivée, jamais supprimée
    created_by       BIGINT REFERENCES users(id) ON DELETE SET NULL,
    created_at       TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE UNIQUE INDEX uq_evaluation_templates_name ON evaluation_templates(company_id, LOWER(name));
-- au plus une grille par défaut par entreprise
CREATE UNIQUE INDEX uq_evaluation_templates_default ON evaluation_templates(company_id) WHERE default_template;

-- Critères pondérés (technique, communication, motivation, culture d'entreprise…)
CREATE TABLE evaluation_criteria (
    id          BIGSERIAL PRIMARY KEY,
    template_id BIGINT NOT NULL REFERENCES evaluation_templates(id) ON DELETE CASCADE,
    label       VARCHAR(100) NOT NULL,
    description VARCHAR(500),
    weight      INT NOT NULL CHECK (weight BETWEEN 1 AND 100),
    sort_order  INT NOT NULL DEFAULT 0
);
CREATE INDEX idx_evaluation_criteria_template ON evaluation_criteria(template_id, sort_order);

-- Évaluation d'une candidature par un évaluateur, avec une grille
CREATE TABLE evaluations (
    id             BIGSERIAL PRIMARY KEY,
    application_id BIGINT NOT NULL REFERENCES applications(id) ON DELETE CASCADE,
    template_id    BIGINT NOT NULL REFERENCES evaluation_templates(id),
    evaluator_id   BIGINT REFERENCES users(id) ON DELETE SET NULL,
    interview_id   BIGINT REFERENCES interviews(id) ON DELETE SET NULL,   -- facultatif : évaluation après un entretien
    status         VARCHAR(20) NOT NULL DEFAULT 'BROUILLON' CHECK (status IN ('BROUILLON', 'SOUMISE')),
    opinion        VARCHAR(20)
                   CHECK (opinion IN ('TRES_FAVORABLE', 'FAVORABLE', 'DEFAVORABLE', 'TRES_DEFAVORABLE')),
    comment        TEXT,
    score          NUMERIC(5,2) CHECK (score BETWEEN 0 AND 100),   -- moyenne pondérée ramenée sur 100
    submitted_at   TIMESTAMP,
    version        BIGINT NOT NULL DEFAULT 0,
    created_at     TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at     TIMESTAMP NOT NULL DEFAULT NOW(),
    UNIQUE (application_id, evaluator_id, template_id),
    -- une évaluation soumise est complète
    CHECK (status <> 'SOUMISE' OR (opinion IS NOT NULL AND score IS NOT NULL AND submitted_at IS NOT NULL))
);
CREATE INDEX idx_evaluations_application ON evaluations(application_id);

-- Note de chaque critère. Libellé et poids sont copiés : modifier la grille ensuite ne change pas les scores rendus.
CREATE TABLE evaluation_scores (
    id            BIGSERIAL PRIMARY KEY,
    evaluation_id BIGINT NOT NULL REFERENCES evaluations(id) ON DELETE CASCADE,
    criterion_id  BIGINT REFERENCES evaluation_criteria(id) ON DELETE SET NULL,
    label         VARCHAR(100) NOT NULL,
    weight        INT NOT NULL CHECK (weight BETWEEN 1 AND 100),
    score         SMALLINT CHECK (score BETWEEN 1 AND 5),   -- NULL tant que le brouillon n'est pas complet
    comment       VARCHAR(1000),
    sort_order    INT NOT NULL DEFAULT 0
);
CREATE INDEX idx_evaluation_scores_evaluation ON evaluation_scores(evaluation_id, sort_order);
