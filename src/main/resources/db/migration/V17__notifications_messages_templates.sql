-- Phase 8.1 : notifications, messagerie par candidature, modèles d'e-mails

-- Notification dans l'application (cloche). Jamais d'information interne (RG7) dans le titre ou le texte.
CREATE TABLE notifications (
    id                BIGSERIAL PRIMARY KEY,
    user_id           BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    notification_type VARCHAR(40) NOT NULL,
    title             VARCHAR(200) NOT NULL,
    body              VARCHAR(1000),
    link              VARCHAR(300),                  -- chemin dans le frontend, ex. /candidat/candidatures/12
    read_at           TIMESTAMP,
    created_at        TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_notifications_user ON notifications(user_id, created_at DESC);
-- compteur des non-lues (cloche)
CREATE INDEX idx_notifications_unread ON notifications(user_id) WHERE read_at IS NULL;

-- Message échangé entre le candidat et l'entreprise, à propos d'une candidature (8.5)
CREATE TABLE messages (
    id             BIGSERIAL PRIMARY KEY,
    application_id BIGINT NOT NULL REFERENCES applications(id) ON DELETE CASCADE,
    sender_id      BIGINT REFERENCES users(id) ON DELETE SET NULL,
    sender_side    VARCHAR(12) NOT NULL CHECK (sender_side IN ('CANDIDAT', 'ENTREPRISE')),
    body           TEXT NOT NULL CHECK (length(body) BETWEEN 1 AND 5000),
    read_at        TIMESTAMP,                         -- lu par l'autre partie
    created_at     TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_messages_application ON messages(application_id, created_at);

-- Modèle d'e-mail personnalisé par une entreprise (8.3) ; sans ligne, le texte par défaut s'applique
CREATE TABLE email_templates (
    id            BIGSERIAL PRIMARY KEY,
    company_id    BIGINT NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    template_type VARCHAR(40) NOT NULL,
    subject       VARCHAR(200) NOT NULL,
    body          TEXT NOT NULL,
    updated_by    BIGINT REFERENCES users(id) ON DELETE SET NULL,
    created_at    TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMP NOT NULL DEFAULT NOW(),
    UNIQUE (company_id, template_type)
);
