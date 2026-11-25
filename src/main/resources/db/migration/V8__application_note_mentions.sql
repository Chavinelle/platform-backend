-- Phase 5.8 : mentions de collègues (@Prénom Nom) dans les notes internes
CREATE TABLE application_note_mentions (
    note_id BIGINT NOT NULL REFERENCES application_notes(id) ON DELETE CASCADE,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    PRIMARY KEY (note_id, user_id)
);
CREATE INDEX idx_note_mentions_user ON application_note_mentions(user_id);
