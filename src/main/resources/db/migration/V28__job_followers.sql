-- « Suivre cette offre » : un membre de l'entreprise reçoit les notifications de l'offre comme l'équipe qui la gère.
CREATE TABLE job_followers (
    job_id  BIGINT NOT NULL REFERENCES jobs(id) ON DELETE CASCADE,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    PRIMARY KEY (job_id, user_id)
);
CREATE INDEX idx_job_followers_user ON job_followers(user_id);
