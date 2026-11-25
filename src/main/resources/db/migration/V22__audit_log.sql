-- Phase 10.5 : journal d'audit des actions sensibles (ajout seulement)
CREATE TABLE audit_logs (
    id          BIGSERIAL PRIMARY KEY,
    occurred_at TIMESTAMP NOT NULL DEFAULT NOW(),
    actor_id    BIGINT,                 -- pas de clé étrangère : le journal ne doit jamais être modifié par une cascade
    actor_email VARCHAR(255),           -- copie au moment de l'action
    actor_role  VARCHAR(30),
    action      VARCHAR(40) NOT NULL,
    target_type VARCHAR(30),
    target_id   BIGINT,
    company_id  BIGINT,
    detail      VARCHAR(500),
    ip_hash     VARCHAR(64)             -- empreinte de l'adresse IP, jamais l'adresse
);
CREATE INDEX idx_audit_logs_time ON audit_logs(occurred_at DESC);
CREATE INDEX idx_audit_logs_action ON audit_logs(action, occurred_at DESC);
CREATE INDEX idx_audit_logs_actor ON audit_logs(actor_id, occurred_at DESC);

-- Ajout seulement : aucune modification ; suppression uniquement au-delà de 12 mois (purge de conservation)
CREATE FUNCTION audit_logs_protect() RETURNS trigger AS $$
BEGIN
    IF TG_OP = 'UPDATE' THEN
        RAISE EXCEPTION 'Le journal d''audit ne peut pas être modifié';
    END IF;
    IF OLD.occurred_at >= NOW() - INTERVAL '12 months' THEN
        RAISE EXCEPTION 'Une entrée du journal d''audit ne peut être supprimée qu''après 12 mois';
    END IF;
    RETURN OLD;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_audit_logs_protect
    BEFORE UPDATE OR DELETE ON audit_logs
    FOR EACH ROW EXECUTE FUNCTION audit_logs_protect();
