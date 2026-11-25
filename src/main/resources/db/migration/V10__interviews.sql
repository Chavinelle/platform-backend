-- Phase 6.1 : entretiens et participants

CREATE TABLE interviews (
    id                    BIGSERIAL PRIMARY KEY,
    application_id        BIGINT NOT NULL REFERENCES applications(id) ON DELETE CASCADE,
    interview_type        VARCHAR(20) NOT NULL
                          CHECK (interview_type IN ('TELEPHONE', 'VISIO', 'PRESENTIEL')),
    status                VARCHAR(20) NOT NULL DEFAULT 'PROPOSE'
                          CHECK (status IN ('PROPOSE', 'CONFIRME', 'REPORTE', 'REALISE', 'ANNULE', 'ABSENT')),
    starts_at             TIMESTAMP NOT NULL,
    duration_minutes      INT NOT NULL CHECK (duration_minutes BETWEEN 15 AND 480),
    ends_at               TIMESTAMP NOT NULL,        -- starts_at + durée : sert à la détection des conflits (RG9)
    location              VARCHAR(255),              -- présentiel (adresse) ou téléphone (numéro à appeler)
    meeting_url           VARCHAR(500),              -- visioconférence
    candidate_message     TEXT,                      -- consignes envoyées au candidat avec l'invitation

    -- réponse du candidat (6.4)
    candidate_response    VARCHAR(20)
                          CHECK (candidate_response IN ('ACCEPTE', 'REFUSE', 'AUTRE_CRENEAU')),
    candidate_comment     TEXT,
    candidate_proposed_at TIMESTAMP,                 -- créneau proposé en retour par le candidat
    responded_at          TIMESTAMP,

    cancel_reason         TEXT,                      -- interne (RG7)

    -- rappels automatiques (6.7) : NULL = pas encore envoyé
    reminder_24h_sent_at  TIMESTAMP,
    reminder_1h_sent_at   TIMESTAMP,

    created_by            BIGINT REFERENCES users(id) ON DELETE SET NULL,
    created_at            TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at            TIMESTAMP NOT NULL DEFAULT NOW(),

    CHECK (ends_at > starts_at),
    CHECK (interview_type <> 'VISIO' OR meeting_url IS NOT NULL),
    CHECK (interview_type <> 'PRESENTIEL' OR location IS NOT NULL)
);
CREATE INDEX idx_interviews_application ON interviews(application_id, starts_at);
CREATE INDEX idx_interviews_period ON interviews(starts_at, ends_at);

-- Membres de l'entreprise qui mènent l'entretien (RG9 : jamais deux entretiens en même temps)
CREATE TABLE interview_participants (
    interview_id BIGINT NOT NULL REFERENCES interviews(id) ON DELETE CASCADE,
    user_id      BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    PRIMARY KEY (interview_id, user_id)
);
CREATE INDEX idx_interview_participants_user ON interview_participants(user_id);
