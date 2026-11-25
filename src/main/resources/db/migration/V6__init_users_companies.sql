-- Candidatures
CREATE TABLE applications (
    id               BIGSERIAL PRIMARY KEY,
    job_id           BIGINT NOT NULL REFERENCES jobs(id) ON DELETE CASCADE,
    candidate_id     BIGINT NOT NULL REFERENCES candidate_profiles(id) ON DELETE CASCADE,
    stage_id         BIGINT REFERENCES pipeline_stages(id),
    status           VARCHAR(20) NOT NULL DEFAULT 'RECUE',
    cover_letter     TEXT,
    source           VARCHAR(20) NOT NULL DEFAULT 'PLATEFORME',
    score            NUMERIC(5,2),
    knockout_flagged BOOLEAN NOT NULL DEFAULT FALSE,
    consent_at       TIMESTAMP NOT NULL,
    applied_at       TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMP NOT NULL DEFAULT NOW(),
    withdrawn_at     TIMESTAMP,
    UNIQUE (job_id, candidate_id)                      -- RG1 : une seule candidature par offre
);
CREATE INDEX idx_applications_candidate ON applications(candidate_id, applied_at DESC);
CREATE INDEX idx_applications_job_stage ON applications(job_id, stage_id);

-- Réponses aux questions de présélection
CREATE TABLE application_answers (
    id              BIGSERIAL PRIMARY KEY,
    application_id  BIGINT NOT NULL REFERENCES applications(id) ON DELETE CASCADE,
    question_id     BIGINT REFERENCES job_questions(id) ON DELETE SET NULL,
    sort_order      INT NOT NULL,
    question_label  VARCHAR(500) NOT NULL,             -- copie de l'intitulé au moment de la candidature
    question_type   VARCHAR(20) NOT NULL,
    answer_text     TEXT,                              -- texte, OUI/NON, option choisie ou tableau JSON pour un choix multiple
    knockout_failed BOOLEAN NOT NULL DEFAULT FALSE
);
CREATE INDEX idx_application_answers_app ON application_answers(application_id, sort_order);

-- Documents joints (copie du CV et de la lettre au moment de postuler)
CREATE TABLE application_documents (
    id             BIGSERIAL PRIMARY KEY,
    application_id BIGINT NOT NULL REFERENCES applications(id) ON DELETE CASCADE,
    kind           VARCHAR(20) NOT NULL,               -- CV ou LETTRE
    original_name  VARCHAR(255) NOT NULL,
    stored_name    VARCHAR(255) NOT NULL UNIQUE,
    content_type   VARCHAR(100) NOT NULL,
    size_bytes     BIGINT NOT NULL,
    created_at     TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_application_documents_app ON application_documents(application_id);

-- Historique des changements d'étape et de statut (RG5)
CREATE TABLE application_history (
    id              BIGSERIAL PRIMARY KEY,
    application_id  BIGINT NOT NULL REFERENCES applications(id) ON DELETE CASCADE,
    from_stage_name VARCHAR(100),
    to_stage_name   VARCHAR(100),
    from_status     VARCHAR(20),
    to_status       VARCHAR(20),
    author_id       BIGINT REFERENCES users(id) ON DELETE SET NULL,
    reason          TEXT,                              -- interne : jamais exposé tel quel au candidat
    created_at      TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_application_history_app ON application_history(application_id, created_at);

-- Favoris
CREATE TABLE saved_jobs (
    id           BIGSERIAL PRIMARY KEY,
    candidate_id BIGINT NOT NULL REFERENCES candidate_profiles(id) ON DELETE CASCADE,
    job_id       BIGINT NOT NULL REFERENCES jobs(id) ON DELETE CASCADE,
    saved_at     TIMESTAMP NOT NULL DEFAULT NOW(),
    UNIQUE (candidate_id, job_id)
);

-- Alertes emploi
CREATE TABLE job_alerts (
    id               BIGSERIAL PRIMARY KEY,
    candidate_id     BIGINT NOT NULL REFERENCES candidate_profiles(id) ON DELETE CASCADE,
    keywords         VARCHAR(200),
    city             VARCHAR(100),
    country          VARCHAR(100),
    contract_type    VARCHAR(30),
    experience_level VARCHAR(20),
    remote_policy    VARCHAR(20),
    frequency        VARCHAR(15) NOT NULL DEFAULT 'QUOTIDIENNE',
    active           BOOLEAN NOT NULL DEFAULT TRUE,
    last_sent_at     TIMESTAMP,
    created_at       TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_job_alerts_candidate ON job_alerts(candidate_id);