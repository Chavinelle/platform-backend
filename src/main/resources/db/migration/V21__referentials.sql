-- Phase 10.4 : référentiels gérés par le super administrateur (secteurs, compétences, villes)
-- Les données restent du texte libre ; le référentiel sert aux suggestions et à la fusion des doublons.
CREATE TABLE referential_items (
    id         BIGSERIAL PRIMARY KEY,
    kind       VARCHAR(20) NOT NULL CHECK (kind IN ('SECTEUR', 'COMPETENCE', 'VILLE')),
    label      VARCHAR(100) NOT NULL CHECK (length(trim(label)) > 0),
    archived   BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP NOT NULL DEFAULT NOW()
);
-- un libellé par référentiel, sans distinction de casse (« Java » et « java » sont la même entrée)
CREATE UNIQUE INDEX uq_referential_items_label ON referential_items(kind, lower(label));
