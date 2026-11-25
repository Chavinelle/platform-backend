-- Phase 11.8 : droit à l'effacement (RGPD, art. 17)
-- Date d'effacement : le compte reste (les candidatures anonymisées gardent les statistiques des entreprises justes),
-- mais il ne contient plus aucune donnée personnelle et ne peut plus être réactivé.
ALTER TABLE users ADD COLUMN erased_at TIMESTAMP;

-- Journal d'audit : toujours en ajout seulement, avec une seule exception, la pseudonymisation de l'auteur
-- d'un compte effacé. Seule la colonne actor_email peut changer, et uniquement vers la valeur fixe
-- « compte-efface-<id>@anonyme.invalid » ; toute autre modification reste refusée.
CREATE OR REPLACE FUNCTION audit_logs_protect() RETURNS trigger AS $$
BEGIN
    IF TG_OP = 'UPDATE' THEN
        IF NEW.actor_email = 'compte-efface-' || OLD.actor_id || '@anonyme.invalid'
           AND (NEW.id, NEW.occurred_at, NEW.actor_id, NEW.actor_role, NEW.action, NEW.target_type,
                NEW.target_id, NEW.company_id, NEW.detail, NEW.ip_hash)
               IS NOT DISTINCT FROM
               (OLD.id, OLD.occurred_at, OLD.actor_id, OLD.actor_role, OLD.action, OLD.target_type,
                OLD.target_id, OLD.company_id, OLD.detail, OLD.ip_hash) THEN
            RETURN NEW;
        END IF;
        RAISE EXCEPTION 'Le journal d''audit ne peut pas être modifié';
    END IF;
    IF OLD.occurred_at >= NOW() - INTERVAL '12 months' THEN
        RAISE EXCEPTION 'Une entrée du journal d''audit ne peut être supprimée qu''après 12 mois';
    END IF;
    RETURN OLD;
END;
$$ LANGUAGE plpgsql;
