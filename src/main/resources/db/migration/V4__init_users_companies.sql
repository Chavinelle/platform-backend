-- Champs supplémentaires du profil candidat
ALTER TABLE candidate_profiles
    ADD COLUMN headline              VARCHAR(150),
    ADD COLUMN birth_date            DATE,
    ADD COLUMN linkedin_url          VARCHAR(255),
    ADD COLUMN github_url            VARCHAR(255),
    ADD COLUMN portfolio_url         VARCHAR(255),
    ADD COLUMN desired_contract_type VARCHAR(30),
    ADD COLUMN desired_location      VARCHAR(150),
    ADD COLUMN mobile                BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN expected_salary       NUMERIC(12,2);

CREATE TABLE experiences (
    id           BIGSERIAL PRIMARY KEY,
    profile_id   BIGINT NOT NULL REFERENCES candidate_profiles(id) ON DELETE CASCADE,
    job_title    VARCHAR(150) NOT NULL,
    company_name VARCHAR(150) NOT NULL,
    location     VARCHAR(150),
    start_date   DATE NOT NULL,
    end_date     DATE,
    current_job  BOOLEAN NOT NULL DEFAULT FALSE,
    description  TEXT
);
CREATE INDEX idx_experiences_profile ON experiences(profile_id);

CREATE TABLE educations (
    id             BIGSERIAL PRIMARY KEY,
    profile_id     BIGINT NOT NULL REFERENCES candidate_profiles(id) ON DELETE CASCADE,
    degree         VARCHAR(150) NOT NULL,
    institution    VARCHAR(150) NOT NULL,
    field_of_study VARCHAR(150),
    start_date     DATE,
    end_date       DATE,
    description    TEXT
);
CREATE INDEX idx_educations_profile ON educations(profile_id);

CREATE TABLE skills (
    id         BIGSERIAL PRIMARY KEY,
    profile_id BIGINT NOT NULL REFERENCES candidate_profiles(id) ON DELETE CASCADE,
    name       VARCHAR(100) NOT NULL,
    level      VARCHAR(20) NOT NULL,
    UNIQUE (profile_id, name)
);

CREATE TABLE languages (
    id         BIGSERIAL PRIMARY KEY,
    profile_id BIGINT NOT NULL REFERENCES candidate_profiles(id) ON DELETE CASCADE,
    name       VARCHAR(80) NOT NULL,
    level      VARCHAR(20) NOT NULL,
    UNIQUE (profile_id, name)
);

CREATE TABLE documents (
    id               BIGSERIAL PRIMARY KEY,
    profile_id       BIGINT NOT NULL REFERENCES candidate_profiles(id) ON DELETE CASCADE,
    doc_type         VARCHAR(30) NOT NULL,
    original_name    VARCHAR(255) NOT NULL,
    stored_name      VARCHAR(255) NOT NULL UNIQUE,
    content_type     VARCHAR(100) NOT NULL,
    size_bytes       BIGINT NOT NULL,
    default_document BOOLEAN NOT NULL DEFAULT FALSE,
    uploaded_at      TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_documents_profile ON documents(profile_id);

-- Un seul CV par défaut par candidat
CREATE UNIQUE INDEX uq_documents_default_cv
    ON documents(profile_id)
    WHERE default_document AND doc_type = 'CV';