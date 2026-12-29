package platform.enums;

/**
 * Événements qui déclenchent une notification.
 * <ul>
 *   <li>{@code audience} : qui peut la recevoir (et donc la voir dans ses préférences, 8.6).</li>
 *   <li>{@code emailMode} : FACULTATIF (e-mail envoyé par le service central selon la préférence),
 *       TOUJOURS (e-mail indispensable envoyé par son propre service : entretien avec .ics, lien d'un test…),
 *       AUCUN (pas d'e-mail pour cet événement).</li>
 * </ul>
 * E-mail facultatif par défaut : activé pour le candidat, désactivé pour l'équipe (boîtes de réception chargées).
 */
public enum NotificationType {
    // ---- reçues par l'équipe de recrutement ----
    CANDIDATURE_RECUE(Audience.ENTREPRISE, EmailMode.FACULTATIF, "Nouvelle candidature"),
    CANDIDATURE_RETIREE(Audience.ENTREPRISE, EmailMode.FACULTATIF, "Candidature retirée par le candidat"),
    ENTRETIEN_PLANIFIE(Audience.ENTREPRISE, EmailMode.TOUJOURS, "Entretien planifié avec vous"),
    ENTRETIEN_REPONSE(Audience.ENTREPRISE, EmailMode.TOUJOURS, "Réponse du candidat à un entretien"),
    TEST_REMIS(Audience.ENTREPRISE, EmailMode.FACULTATIF, "Test remis par un candidat"),
    EVALUATION_SOUMISE(Audience.ENTREPRISE, EmailMode.FACULTATIF, "Évaluation soumise par un collègue"),
    MENTION(Audience.ENTREPRISE, EmailMode.FACULTATIF, "Mention dans une note"),
    RECOMMANDATION(Audience.ENTREPRISE, EmailMode.FACULTATIF, "Recommandation d'un manager sur un candidat"),

    // ---- reçues par le candidat ----
    CANDIDATURE_ETAPE(Audience.CANDIDAT, EmailMode.AUCUN, "Avancement de votre candidature"),
    ENTRETIEN_INVITATION(Audience.CANDIDAT, EmailMode.TOUJOURS, "Invitation à un entretien"),
    TEST_RECU(Audience.CANDIDAT, EmailMode.TOUJOURS, "Test en ligne reçu"),
    VIVIER(Audience.CANDIDAT, EmailMode.TOUJOURS, "Vivier de talents et postes proposés"),

    // ---- les deux ----
    ENTRETIEN_MODIFIE(Audience.TOUS, EmailMode.TOUJOURS, "Entretien reporté"),
    ENTRETIEN_ANNULE(Audience.TOUS, EmailMode.TOUJOURS, "Entretien annulé"),
    MESSAGE_RECU(Audience.TOUS, EmailMode.FACULTATIF, "Nouveau message");

    public enum Audience { CANDIDAT, ENTREPRISE, TOUS }

    public enum EmailMode { FACULTATIF, TOUJOURS, AUCUN }

    private final Audience audience;
    private final EmailMode emailMode;
    private final String label;

    NotificationType(Audience audience, EmailMode emailMode, String label) {
        this.audience = audience;
        this.emailMode = emailMode;
        this.label = label;
    }

    public Audience audience() {
        return audience;
    }

    public EmailMode emailMode() {
        return emailMode;
    }

    /** Libellé affiché dans les préférences de notification. */
    public String label() {
        return label;
    }

    /** Ce type concerne-t-il un candidat ({@code candidate}) ou un membre d'entreprise ? */
    public boolean concerns(boolean candidate) {
        return audience == Audience.TOUS || (candidate ? audience == Audience.CANDIDAT : audience == Audience.ENTREPRISE);
    }

    /** E-mail facultatif : activé par défaut pour le candidat, désactivé pour l'équipe. */
    public boolean defaultEmail(boolean candidate) {
        return emailMode == EmailMode.FACULTATIF && candidate;
    }
}
