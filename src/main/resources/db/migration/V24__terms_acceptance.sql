-- Phase 10.7 : preuve de l'acceptation des conditions d'utilisation et de la politique de confidentialité
ALTER TABLE users ADD COLUMN terms_accepted_at TIMESTAMP;      -- NULL : compte créé avant, par invitation ou par un recruteur
