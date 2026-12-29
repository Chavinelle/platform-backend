-- Recommandation d'un manager sur une candidature : retenir ou ne pas retenir.
-- Simple avis : la décision (étape, rejet, embauche) reste aux RH. Une recommandation par personne et par candidature.
CREATE TABLE application_recommendations (
    id             BIGSERIAL PRIMARY KEY,
    application_id BIGINT NOT NULL REFERENCES applications(id) ON DELETE CASCADE,
    author_id      BIGINT REFERENCES users(id) ON DELETE SET NULL,
    verdict        VARCHAR(20) NOT NULL CHECK (verdict IN ('RETENIR', 'NE_PAS_RETENIR')),
    comment        TEXT CHECK (comment IS NULL OR length(comment) <= 1000),
    created_at     TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at     TIMESTAMP NOT NULL DEFAULT NOW(),
    UNIQUE (application_id, author_id)
);
CREATE INDEX idx_application_recommendations_application ON application_recommendations(application_id);
