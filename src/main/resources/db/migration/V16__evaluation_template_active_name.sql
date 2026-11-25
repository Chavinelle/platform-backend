-- Phase 7.2 : le nom d'une grille n'est unique que parmi les grilles actives.
-- Modifier les critères d'une grille déjà utilisée archive l'ancienne version et en crée une nouvelle sous le même nom.
DROP INDEX uq_evaluation_templates_name;
CREATE UNIQUE INDEX uq_evaluation_templates_name ON evaluation_templates(company_id, LOWER(name)) WHERE NOT archived;
