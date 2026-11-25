-- Phase 10.3 : signalements d'offres et modération par le super administrateur

-- Offre retirée par la modération : invisible au public, l'entreprise ne peut pas la republier elle-même
ALTER TABLE jobs ADD COLUMN moderated_at TIMESTAMP;
ALTER TABLE jobs ADD COLUMN moderation_reason TEXT;

CREATE TABLE job_reports (
    id               BIGSERIAL PRIMARY KEY,
    job_id           BIGINT NOT NULL REFERENCES jobs(id) ON DELETE CASCADE,
    reason           VARCHAR(30) NOT NULL CHECK (reason IN ('FRAUDULEUSE', 'DISCRIMINATOIRE', 'TROMPEUSE', 'AUTRE')),
    comment          TEXT CHECK (comment IS NULL OR length(comment) <= 2000),
    reporter_id      BIGINT REFERENCES users(id) ON DELETE SET NULL,   -- si la personne était connectée
    reporter_ip_hash VARCHAR(64),                                      -- empreinte de l'adresse IP (anti-abus), jamais l'adresse
    status           VARCHAR(20) NOT NULL DEFAULT 'OUVERT' CHECK (status IN ('OUVERT', 'CLASSE', 'RETENU')),
    handled_by       BIGINT REFERENCES users(id) ON DELETE SET NULL,
    handled_at       TIMESTAMP,
    created_at       TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_job_reports_status ON job_reports(status, job_id);
CREATE INDEX idx_job_reports_ip ON job_reports(reporter_ip_hash, created_at);
