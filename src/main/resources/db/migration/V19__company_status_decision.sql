-- Phase 10.1 : décision du super administrateur sur une entreprise (validation, refus, suspension)
ALTER TABLE companies ADD COLUMN status_reason TEXT;            -- motif du refus ou de la suspension
ALTER TABLE companies ADD COLUMN status_changed_at TIMESTAMP;
CREATE INDEX idx_companies_status ON companies(status, created_at);
