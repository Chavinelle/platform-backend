package platform.enums;

import java.util.List;
import java.util.Set;

/**
 * E-mails envoyés au candidat que chaque entreprise peut personnaliser (8.3).
 * Variables écrites entre accolades, ex. {prenom} ; {prénom} est accepté comme synonyme de {prenom}.
 * {@code required} : variables indispensables (sans elles, le candidat ne saurait pas quand venir ou où cliquer).
 */
public enum EmailTemplateType {

    CANDIDATURE_RECUE(
            "Accusé de réception de candidature",
            "Envoyé au candidat dès qu'il postule sur la plateforme.",
            "Candidature reçue – {poste} – {entreprise}",
            """
            Bonjour {prenom},

            Nous avons bien reçu votre candidature au poste « {poste} » et nous vous remercions de l'intérêt que vous portez à {entreprise}.

            Notre équipe va l'étudier avec attention. Vous pouvez suivre son avancement dans votre espace :
            {lien}

            Cordialement,
            L'équipe recrutement de {entreprise}""",
            List.of(Var.LIEN_CANDIDATURE), Set.of()),

    REJET(
            "Réponse négative",
            "Proposé au recruteur lors d'un rejet ; il peut encore le modifier avant l'envoi (RG6).",
            "Votre candidature « {poste} » – {entreprise}",
            """
            Bonjour {prenom},

            Nous vous remercions de l'intérêt que vous avez porté au poste « {poste} » chez {entreprise} et du temps que vous avez consacré à votre candidature.

            Après une étude attentive de votre dossier, nous sommes au regret de vous informer que nous ne donnerons pas suite à votre candidature.

            Nous vous souhaitons pleine réussite dans vos recherches.

            Cordialement,
            L'équipe recrutement de {entreprise}""",
            List.of(), Set.of()),

    EMBAUCHE(
            "Annonce d'embauche",
            "Proposé au recruteur quand il marque un candidat comme embauché ; il peut encore le modifier avant l'envoi.",
            "Bonne nouvelle pour votre candidature « {poste} » – {entreprise}",
            """
            Bonjour {prenom},

            Nous avons le plaisir de vous annoncer que votre candidature au poste « {poste} » a été retenue : {entreprise} souhaite vous accueillir dans son équipe.

            Nous vous contacterons très prochainement pour les prochaines étapes (proposition, contrat et date d'arrivée).

            Félicitations, et merci pour votre engagement tout au long du processus.

            Cordialement,
            L'équipe recrutement de {entreprise}""",
            List.of(), Set.of()),

    ENTRETIEN_INVITATION(
            "Invitation à un entretien",
            "Envoyé au candidat quand un entretien est planifié (le fichier d'agenda .ics est joint automatiquement).",
            "Invitation à un entretien – {poste} – {entreprise}",
            """
            Bonjour {prenom},

            {entreprise} vous invite à un entretien pour le poste « {poste} ».

            {details}
            Pour confirmer votre présence ou proposer un autre créneau, rendez-vous dans votre espace :
            {lien}

            Le fichier joint (.ics) permet d'ajouter l'entretien à votre agenda.

            Cordialement,
            L'équipe recrutement de {entreprise}""",
            List.of(Var.DATE_ENTRETIEN, Var.DETAILS, Var.LIEN_CANDIDATURE), Set.of("details")),

    ENTRETIEN_REPORT(
            "Report d'un entretien",
            "Envoyé au candidat quand un entretien change de créneau (.ics mis à jour joint automatiquement).",
            "Entretien reporté – {poste} – {entreprise}",
            """
            Bonjour {prenom},

            Votre entretien du {ancienne_date} pour le poste « {poste} » est reporté. Voici le nouveau créneau :

            {details}
            Merci de confirmer ce nouveau créneau (ou d'en proposer un autre) dans votre espace :
            {lien}

            Le fichier joint met à jour l'entretien dans votre agenda.

            Cordialement,
            L'équipe recrutement de {entreprise}""",
            List.of(Var.ANCIENNE_DATE, Var.DATE_ENTRETIEN, Var.DETAILS, Var.LIEN_CANDIDATURE), Set.of("details")),

    ENTRETIEN_ANNULATION(
            "Annulation d'un entretien",
            "Envoyé au candidat quand l'entreprise annule un entretien (le motif interne n'est jamais transmis).",
            "Entretien annulé – {poste} – {entreprise}",
            """
            Bonjour {prenom},

            Nous sommes au regret de vous informer que l'entretien du {date_entretien} pour le poste « {poste} » est annulé.

            {message}

            Le fichier joint retire cet entretien de votre agenda.

            Cordialement,
            L'équipe recrutement de {entreprise}""",
            List.of(Var.DATE_ENTRETIEN, Var.MESSAGE), Set.of()),

    TEST_ENVOI(
            "Envoi d'un test en ligne",
            "Envoyé au candidat avec son lien personnel vers le test.",
            "Test en ligne – {poste} – {entreprise}",
            """
            Bonjour {prenom},

            Dans le cadre de votre candidature au poste « {poste} », {entreprise} vous propose un test en ligne : « {test} ».

            {message}

            • {nb_questions} question(s), durée : {duree} minutes
            • À commencer avant le {date_limite}

            Le minuteur démarre quand vous cliquez sur « Commencer » : prévoyez {duree} minutes sans interruption.
            Vos réponses sont enregistrées au fur et à mesure, et le test est remis automatiquement à la fin du temps.

            Votre lien personnel (ne le partagez pas) :
            {lien}

            Cordialement,
            L'équipe recrutement de {entreprise}""",
            List.of(Var.TEST, Var.NB_QUESTIONS, Var.DUREE, Var.DATE_LIMITE, Var.MESSAGE, Var.LIEN_TEST), Set.of("lien"));

    /** Variable : nom (sans accolades), description pour l'interface, exemple pour l'aperçu. */
    public record Var(String name, String description, String example) {
        public static final Var PRENOM = new Var("prenom", "Prénom du candidat", "Awa");
        public static final Var NOM = new Var("nom", "Nom du candidat", "Kouassi");
        public static final Var POSTE = new Var("poste", "Intitulé de l'offre", "Développeur Java");
        public static final Var ENTREPRISE = new Var("entreprise", "Nom de votre entreprise", "Exemple SA");
        static final Var LIEN_CANDIDATURE = new Var("lien", "Lien vers la candidature dans l'espace du candidat",
                "https://exemple.org/candidat/candidatures/42");
        static final Var LIEN_TEST = new Var("lien", "Lien personnel vers le test (obligatoire)",
                "https://exemple.org/test/AbCdEf123");
        static final Var DATE_ENTRETIEN = new Var("date_entretien", "Date et heure de l'entretien",
                "mardi 4 mars 2025 à 14:30");
        static final Var ANCIENNE_DATE = new Var("ancienne_date", "Date et heure prévues avant le report",
                "lundi 3 mars 2025 à 10:00");
        static final Var DETAILS = new Var("details", "Bloc date, durée, type, lieu ou lien et consignes (obligatoire)",
                "Date : mardi 4 mars 2025 à 14:30 (durée : 45 min)\nType : visioconférence\nLien de la visioconférence : https://visio.exemple.org/abc\n");
        static final Var MESSAGE = new Var("message", "Message facultatif saisi par le recruteur (vide sinon)",
                "Nous restons à votre disposition pour toute question.");
        static final Var TEST = new Var("test", "Titre du test", "Test technique Java");
        static final Var NB_QUESTIONS = new Var("nb_questions", "Nombre de questions", "12");
        static final Var DUREE = new Var("duree", "Durée du test en minutes", "45");
        static final Var DATE_LIMITE = new Var("date_limite", "Date limite pour commencer", "vendredi 7 mars 2025 à 18:00");
    }

    private final String label;
    private final String description;
    private final String defaultSubject;
    private final String defaultBody;
    private final List<Var> variables;
    private final Set<String> required;

    EmailTemplateType(String label, String description, String defaultSubject, String defaultBody,
                      List<Var> specific, Set<String> required) {
        this.label = label;
        this.description = description;
        this.defaultSubject = defaultSubject;
        this.defaultBody = defaultBody;
        this.variables = java.util.stream.Stream.concat(
                java.util.stream.Stream.of(Var.PRENOM, Var.NOM, Var.POSTE, Var.ENTREPRISE), specific.stream()).toList();
        this.required = required;
    }

    public String label() { return label; }
    public String description() { return description; }
    public String defaultSubject() { return defaultSubject; }
    public String defaultBody() { return defaultBody; }
    public List<Var> variables() { return variables; }
    public Set<String> required() { return required; }
}
