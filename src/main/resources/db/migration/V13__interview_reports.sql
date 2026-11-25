-- Phase 6.8 : compte rendu d'entretien (interne, RG7)
-- Un compte rendu par participant et par entretien ; RG10 : on ne voit ceux des autres qu'après avoir rendu le sien.
CREATE TABLE interview_reports (
    id           BIGSERIAL PRIMARY KEY,
    interview_id BIGINT NOT NULL REFERENCES interviews(id) ON DELETE CASCADE,
    author_id    BIGINT REFERENCES users(id) ON DELETE SET NULL,
    opinion      VARCHAR(20) NOT NULL
                 CHECK (opinion IN ('TRES_FAVORABLE', 'FAVORABLE', 'DEFAVORABLE', 'TRES_DEFAVORABLE')),
    content      TEXT NOT NULL,
    created_at   TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at   TIMESTAMP NOT NULL DEFAULT NOW(),
    UNIQUE (interview_id, author_id)
);
CREATE INDEX idx_interview_reports_interview ON interview_reports(interview_id);
