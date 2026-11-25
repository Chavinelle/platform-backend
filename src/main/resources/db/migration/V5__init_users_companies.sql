-- Profil public de l'entreprise
ALTER TABLE companies
    ADD COLUMN banner_path  VARCHAR(255),
    ADD COLUMN core_values  TEXT,
    ADD COLUMN city         VARCHAR(100),
    ADD COLUMN linkedin_url VARCHAR(255),
    ADD COLUMN facebook_url VARCHAR(255),
    ADD COLUMN x_url        VARCHAR(255);

-- Services / départements
CREATE TABLE departments (
    id         BIGSERIAL PRIMARY KEY,
    company_id BIGINT NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    name       VARCHAR(100) NOT NULL,
    UNIQUE (company_id, name)
);

-- Invitations de collaborateurs
CREATE TABLE invitations (
    id          BIGSERIAL PRIMARY KEY,
    company_id  BIGINT NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    email       VARCHAR(255) NOT NULL,
    role_id     SMALLINT NOT NULL REFERENCES roles(id),
    token_hash  VARCHAR(64) NOT NULL UNIQUE,
    status      VARCHAR(20) NOT NULL DEFAULT 'EN_ATTENTE',
    invited_by  BIGINT NOT NULL REFERENCES users(id),
    expires_at  TIMESTAMP NOT NULL,
    created_at  TIMESTAMP NOT NULL DEFAULT NOW(),
    accepted_at TIMESTAMP
);
CREATE INDEX idx_invitations_company ON invitations(company_id);
-- une seule invitation en attente par adresse et par entreprise
CREATE UNIQUE INDEX uq_invitations_pending
    ON invitations(company_id, lower(email)) WHERE status = 'EN_ATTENTE';

-- Offres d'emploi
CREATE TABLE jobs (
    id               BIGSERIAL PRIMARY KEY,
    company_id       BIGINT NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    department_id    BIGINT REFERENCES departments(id) ON DELETE SET NULL,
    created_by       BIGINT NOT NULL REFERENCES users(id),
    manager_id       BIGINT REFERENCES users(id) ON DELETE SET NULL,
    title            VARCHAR(150) NOT NULL,
    description      TEXT,
    missions         TEXT,
    required_profile TEXT,
    benefits         TEXT,
    contract_type    VARCHAR(30),
    experience_level VARCHAR(20),
    city             VARCHAR(100),
    country          VARCHAR(100),
    remote_policy    VARCHAR(20) NOT NULL DEFAULT 'SUR_SITE',
    salary_min       NUMERIC(12,2),
    salary_max       NUMERIC(12,2),
    salary_currency  VARCHAR(3),
    positions_count  INT NOT NULL DEFAULT 1 CHECK (positions_count > 0),
    deadline         DATE,
    publish_at       TIMESTAMP,
    status           VARCHAR(30) NOT NULL DEFAULT 'BROUILLON',
    published_at     TIMESTAMP,
    closed_at        TIMESTAMP,
    views_count      INT NOT NULL DEFAULT 0,
    is_template      BOOLEAN NOT NULL DEFAULT FALSE,
    template_name    VARCHAR(100),
    created_at       TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMP NOT NULL DEFAULT NOW(),
    CHECK (salary_max IS NULL OR salary_min IS NULL OR salary_max >= salary_min)
);
CREATE INDEX idx_jobs_company ON jobs(company_id);
CREATE INDEX idx_jobs_status  ON jobs(status, published_at);

CREATE TABLE job_skills (
    job_id BIGINT NOT NULL REFERENCES jobs(id) ON DELETE CASCADE,
    name   VARCHAR(100) NOT NULL,
    PRIMARY KEY (job_id, name)
);

CREATE TABLE job_evaluators (
    job_id  BIGINT NOT NULL REFERENCES jobs(id) ON DELETE CASCADE,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    PRIMARY KEY (job_id, user_id)
);

-- Questions de présélection
CREATE TABLE job_questions (
    id              BIGSERIAL PRIMARY KEY,
    job_id          BIGINT NOT NULL REFERENCES jobs(id) ON DELETE CASCADE,
    sort_order      INT NOT NULL,
    label           VARCHAR(500) NOT NULL,
    question_type   VARCHAR(20) NOT NULL,
    required        BOOLEAN NOT NULL DEFAULT TRUE,
    knockout        BOOLEAN NOT NULL DEFAULT FALSE,   -- éliminatoire
    expected_answer VARCHAR(3)                        -- OUI ou NON, pour une question OUI_NON éliminatoire
);
CREATE INDEX idx_job_questions_job ON job_questions(job_id, sort_order);

CREATE TABLE job_question_options (
    id          BIGSERIAL PRIMARY KEY,
    question_id BIGINT NOT NULL REFERENCES job_questions(id) ON DELETE CASCADE,
    sort_order  INT NOT NULL,
    label       VARCHAR(255) NOT NULL,
    accepted    BOOLEAN NOT NULL DEFAULT TRUE         -- réponse acceptée pour une question éliminatoire
);

-- Étapes du processus de recrutement
CREATE TABLE pipeline_stages (
    id         BIGSERIAL PRIMARY KEY,
    company_id BIGINT NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    job_id     BIGINT REFERENCES jobs(id) ON DELETE CASCADE,   -- NULL = modèle par défaut de l'entreprise
    name       VARCHAR(100) NOT NULL,
    sort_order INT NOT NULL,
    color      VARCHAR(7) NOT NULL DEFAULT '#64748b',
    kind       VARCHAR(20) NOT NULL DEFAULT 'STANDARD'
);
CREATE INDEX idx_pipeline_job     ON pipeline_stages(job_id, sort_order);
CREATE INDEX idx_pipeline_company ON pipeline_stages(company_id) WHERE job_id IS NULL;