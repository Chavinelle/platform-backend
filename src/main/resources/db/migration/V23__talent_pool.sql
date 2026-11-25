-- Phase 10.6 : vivier de talents de chaque entreprise
CREATE TABLE talent_pool_entries (
    id                    BIGSERIAL PRIMARY KEY,
    company_id            BIGINT NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    candidate_id          BIGINT NOT NULL REFERENCES candidate_profiles(id) ON DELETE CASCADE,
    source_application_id BIGINT REFERENCES applications(id) ON DELETE SET NULL,
    added_by              BIGINT REFERENCES users(id) ON DELETE SET NULL,
    note                  TEXT CHECK (note IS NULL OR length(note) <= 2000),   -- interne (RG7)
    added_at              TIMESTAMP NOT NULL DEFAULT NOW(),
    last_activity_at      TIMESTAMP NOT NULL DEFAULT NOW(),
    expires_at            TIMESTAMP NOT NULL,                                   -- dernière activité + 24 mois (RGPD)
    UNIQUE (company_id, candidate_id)
);
CREATE INDEX idx_talent_pool_company ON talent_pool_entries(company_id, last_activity_at DESC);
CREATE INDEX idx_talent_pool_candidate ON talent_pool_entries(candidate_id);
CREATE INDEX idx_talent_pool_expiry ON talent_pool_entries(expires_at);

CREATE TABLE talent_pool_entry_tags (
    entry_id BIGINT NOT NULL REFERENCES talent_pool_entries(id) ON DELETE CASCADE,
    tag      VARCHAR(50) NOT NULL,
    PRIMARY KEY (entry_id, tag)
);

-- Listes nommées (ex. « Profils Java à relancer »)
CREATE TABLE talent_lists (
    id         BIGSERIAL PRIMARY KEY,
    company_id BIGINT NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    name       VARCHAR(100) NOT NULL CHECK (length(trim(name)) > 0),
    created_by BIGINT REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE UNIQUE INDEX uq_talent_lists_name ON talent_lists(company_id, lower(name));

CREATE TABLE talent_list_members (
    list_id  BIGINT NOT NULL REFERENCES talent_lists(id) ON DELETE CASCADE,
    entry_id BIGINT NOT NULL REFERENCES talent_pool_entries(id) ON DELETE CASCADE,
    PRIMARY KEY (list_id, entry_id)
);
