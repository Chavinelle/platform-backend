-- Sécurité : date du dernier changement de mot de passe.
-- Les jetons émis avant cette date sont refusés : réinitialiser son mot de passe ferme les sessions ouvertes.
ALTER TABLE users ADD COLUMN password_changed_at TIMESTAMP;
