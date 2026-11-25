-- Phase 6.5 : verrou optimiste sur les entretiens.
-- Le recruteur (report, annulation) et le candidat (réponse) envoient la version qu'ils ont vue :
-- si l'autre a agi entre-temps, l'action est refusée au lieu d'écraser silencieusement la sienne.
ALTER TABLE interviews ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
