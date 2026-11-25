-- Phase 7.1 : tests en ligne (QCM, questions ouvertes, exercice de code)

-- Banque de questions de l'entreprise
CREATE TABLE test_questions (
    id            BIGSERIAL PRIMARY KEY,
    company_id    BIGINT NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    question_type VARCHAR(20) NOT NULL CHECK (question_type IN ('QCM_UNIQUE', 'QCM_MULTIPLE', 'TEXTE', 'CODE')),
    statement     TEXT NOT NULL,
    points        INT NOT NULL DEFAULT 1 CHECK (points BETWEEN 1 AND 100),
    category      VARCHAR(50),                      -- classement dans la banque (ex. « Java », « SQL »)
    archived      BOOLEAN NOT NULL DEFAULT FALSE,
    created_by    BIGINT REFERENCES users(id) ON DELETE SET NULL,
    created_at    TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_test_questions_company ON test_questions(company_id, archived);

-- Choix d'une question QCM (correct = bonne réponse, jamais envoyé au candidat)
CREATE TABLE test_question_options (
    id          BIGSERIAL PRIMARY KEY,
    question_id BIGINT NOT NULL REFERENCES test_questions(id) ON DELETE CASCADE,
    label       VARCHAR(500) NOT NULL,
    correct     BOOLEAN NOT NULL DEFAULT FALSE,
    sort_order  INT NOT NULL DEFAULT 0
);
CREATE INDEX idx_test_question_options_question ON test_question_options(question_id, sort_order);

-- Test : une sélection ordonnée de questions de la banque, avec une durée
CREATE TABLE tests (
    id               BIGSERIAL PRIMARY KEY,
    company_id       BIGINT NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    title            VARCHAR(150) NOT NULL,
    instructions     TEXT,
    duration_minutes INT NOT NULL CHECK (duration_minutes BETWEEN 5 AND 240),
    archived         BOOLEAN NOT NULL DEFAULT FALSE,
    created_by       BIGINT REFERENCES users(id) ON DELETE SET NULL,
    created_at       TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_tests_company ON tests(company_id, archived);

CREATE TABLE test_items (
    test_id     BIGINT NOT NULL REFERENCES tests(id) ON DELETE CASCADE,
    question_id BIGINT NOT NULL REFERENCES test_questions(id),
    sort_order  INT NOT NULL,
    PRIMARY KEY (test_id, sort_order)              -- une même question n'apparaît qu'une fois : vérifié par le service
);
CREATE INDEX idx_test_items_question ON test_items(question_id);

-- Passage d'un test par un candidat, via un lien unique (seule l'empreinte du jeton est stockée)
CREATE TABLE test_attempts (
    id               BIGSERIAL PRIMARY KEY,
    test_id          BIGINT NOT NULL REFERENCES tests(id),
    application_id   BIGINT NOT NULL REFERENCES applications(id) ON DELETE CASCADE,
    token_hash       VARCHAR(64) NOT NULL UNIQUE,
    status           VARCHAR(20) NOT NULL DEFAULT 'ENVOYE'
                     CHECK (status IN ('ENVOYE', 'COMMENCE', 'TERMINE', 'EXPIRE', 'CORRIGE')),
    deadline         TIMESTAMP NOT NULL,             -- date limite pour commencer
    duration_minutes INT NOT NULL CHECK (duration_minutes BETWEEN 5 AND 240),   -- copiée du test à l'envoi
    started_at       TIMESTAMP,
    must_finish_by   TIMESTAMP,                      -- started_at + durée : le minuteur côté serveur
    submitted_at     TIMESTAMP,
    auto_score       NUMERIC(7,2),                   -- points des QCM (correction automatique)
    manual_score     NUMERIC(7,2),                   -- points des questions ouvertes / code (correction manuelle)
    max_score        NUMERIC(7,2),
    score_percent    NUMERIC(5,2) CHECK (score_percent BETWEEN 0 AND 100),
    sent_by          BIGINT REFERENCES users(id) ON DELETE SET NULL,
    version          BIGINT NOT NULL DEFAULT 0,
    created_at       TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMP NOT NULL DEFAULT NOW(),
    CHECK (status = 'ENVOYE' OR status = 'EXPIRE' OR started_at IS NOT NULL)
);
CREATE INDEX idx_test_attempts_application ON test_attempts(application_id);
-- un seul passage en attente ou en cours par test et par candidature
CREATE UNIQUE INDEX uq_test_attempts_open ON test_attempts(test_id, application_id)
    WHERE status IN ('ENVOYE', 'COMMENCE');

-- Réponse du candidat ; énoncé, type et points sont copiés pour que le résultat reste lisible et juste
CREATE TABLE test_attempt_answers (
    id                  BIGSERIAL PRIMARY KEY,
    attempt_id          BIGINT NOT NULL REFERENCES test_attempts(id) ON DELETE CASCADE,
    question_id         BIGINT REFERENCES test_questions(id) ON DELETE SET NULL,
    question_type       VARCHAR(20) NOT NULL CHECK (question_type IN ('QCM_UNIQUE', 'QCM_MULTIPLE', 'TEXTE', 'CODE')),
    statement           TEXT NOT NULL,
    points              INT NOT NULL,
    sort_order          INT NOT NULL DEFAULT 0,
    answer_text         TEXT,                        -- question ouverte ou code
    selected_option_ids TEXT,                        -- QCM : identifiants choisis (JSON)
    auto_correct        BOOLEAN,                     -- QCM : bonne réponse ? (NULL pour une question ouverte)
    points_awarded      NUMERIC(6,2),
    grader_comment      TEXT,                        -- interne (RG7)
    UNIQUE (attempt_id, question_id)
);
CREATE INDEX idx_test_attempt_answers_attempt ON test_attempt_answers(attempt_id, sort_order);
