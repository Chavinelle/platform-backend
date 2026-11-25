-- Phase 5.7 : notation rapide, étiquettes et notes privées sur les candidatures

-- Note de l'équipe sur 5 étoiles (NULL = pas encore notée)
ALTER TABLE applications ADD COLUMN rating SMALLINT CHECK (rating BETWEEN 1 AND 5);

-- Étiquettes libres (ex. « Développeurs juniors »)
CREATE TABLE application_tags (
    application_id BIGINT NOT NULL REFERENCES applications(id) ON DELETE CASCADE,
    name           VARCHAR(30) NOT NULL,
    PRIMARY KEY (application_id, name)
);
CREATE INDEX idx_application_tags_name ON application_tags(LOWER(name));

-- Notes internes (RG7 : jamais visibles par le candidat)
CREATE TABLE application_notes (
    id             BIGSERIAL PRIMARY KEY,
    application_id BIGINT NOT NULL REFERENCES applications(id) ON DELETE CASCADE,
    author_id      BIGINT REFERENCES users(id) ON DELETE SET NULL,
    content        TEXT NOT NULL,
    created_at     TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at     TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_application_notes_app ON application_notes(application_id, created_at);
