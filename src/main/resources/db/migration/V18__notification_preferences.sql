-- Phase 8.6 : préférences de notification par utilisateur et par type d'événement.
-- Sans ligne, les valeurs par défaut s'appliquent (voir NotificationType).
CREATE TABLE notification_preferences (
    id                BIGSERIAL PRIMARY KEY,
    user_id           BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    notification_type VARCHAR(40) NOT NULL,
    in_app            BOOLEAN NOT NULL,
    email             BOOLEAN NOT NULL,
    updated_at        TIMESTAMP NOT NULL DEFAULT NOW(),
    UNIQUE (user_id, notification_type)
);
