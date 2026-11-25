-- Phase 6.3 : version de l'événement d'agenda (.ics).
-- Incrémentée à chaque report ou annulation : l'agenda du destinataire met à jour l'événement au lieu d'en créer un second.
ALTER TABLE interviews ADD COLUMN ics_sequence INT NOT NULL DEFAULT 0;
