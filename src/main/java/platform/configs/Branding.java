package platform.configs;

/**
 * Identité de la plateforme : Azo (« azɔ̌ » : le travail, en fon).
 * Seul endroit où le nom est écrit : e-mails, rapport PDF, invitations d'agenda, documentation de l'API.
 */
public final class Branding {

    /** Nom de la plateforme. */
    public static final String NAME = "Azo";

    /** Accroche, reprise sur l'accueil et dans le pied de page de l'application. */
    public static final String TAGLINE = "L'emploi, en toute clarté";

    /** Signature des e-mails envoyés au nom de la plateforme (et non d'une entreprise). */
    public static final String SIGNATURE = "L'équipe " + NAME;

    private Branding() {
    }
}
