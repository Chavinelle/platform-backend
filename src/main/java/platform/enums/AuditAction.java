package platform.enums;

/** Actions sensibles inscrites au journal d'audit (10.5). */
public enum AuditAction {
    CONNEXION("Connexion"),
    CONNEXION_ECHEC("Connexion refusée"),
    SUPERADMIN_CREE("Super administrateur créé"),
    ENTREPRISE_DECISION("Décision sur une entreprise"),
    COMPTE_STATUT("Statut d'un compte"),
    MODERATION("Modération d'une offre"),
    REFERENTIEL("Référentiel modifié"),
    ROLE_EQUIPE("Rôle d'un membre"),
    MEMBRE_DESACTIVE("Membre désactivé"),
    CANDIDATURE_REJET("Candidature rejetée"),
    EXPORT_CANDIDATURES("Export de candidatures"),
    EXPORT_RAPPORT("Export d'un rapport"),
    COMPTE_EFFACE("Données d'un compte effacées");

    private final String label;

    AuditAction(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
