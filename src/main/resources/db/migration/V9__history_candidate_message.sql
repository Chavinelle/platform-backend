-- Phase 5.9 : message envoyé au candidat lors d'un rejet (RG6).
-- Contrairement à « reason » (motif interne), ce texte est destiné au candidat et peut lui être affiché.
ALTER TABLE application_history ADD COLUMN candidate_message TEXT;
