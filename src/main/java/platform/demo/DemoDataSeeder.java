package platform.demo;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import platform.entities.*;
import platform.enums.*;
import platform.security.Actor;
import platform.services.EvaluationTemplateService;
import platform.services.PipelineService;
import platform.storage.FileKind;
import platform.storage.FileStorageService;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Jeu de données de démonstration (12.3), chargé au démarrage avec le profil {@code demo}
 * (ex. {@code SPRING_PROFILES_ACTIVE=demo} en local, {@code prod,demo} en ligne).
 * <ul>
 *   <li>Idempotent : rien n'est fait si les comptes de démonstration existent déjà.</li>
 *   <li>Aucun e-mail : les données sont écrites directement (adresses fictives en {@value #DOMAIN}),
 *       et les rappels des entretiens à venir sont marqués comme déjà envoyés.</li>
 *   <li>Reproductible : tirage pseudo-aléatoire à graine fixe ; dates relatives au jour du chargement
 *       (candidatures réparties sur les 90 derniers jours, pour des statistiques parlantes).</li>
 *   <li>Toutes les personnes et entreprises sont fictives.</li>
 * </ul>
 * Mot de passe commun des comptes : {@value #PASSWORD} (super administrateur : variables SUPERADMIN_*).
 */
@Slf4j
@Component
@Profile("demo")
@Order(100)                                  // après la création du super administrateur
@RequiredArgsConstructor
public class DemoDataSeeder implements ApplicationRunner {

    public static final String DOMAIN = "demo.example.org";
    public static final String PASSWORD = "Demo2026!";

    private final EntityManager em;
    private final TransactionTemplate tx;
    private final PasswordEncoder passwordEncoder;
    private final PipelineService pipelineService;
    private final EvaluationTemplateService evaluationTemplates;
    private final FileStorageService storage;

    private final Random random = new Random(2026);
    private LocalDateTime now;
    private String passwordHash;
    private final Map<String, Role> roles = new HashMap<>();
    private int slot;

    /** Ramène un horaire entre 9 h et 17 h, le même jour (entretiens passés). */
    private static LocalDateTime workingHours(LocalDateTime t) {
        return t.withHour(9 + t.getHour() % 9).withMinute(t.getHour() % 2 == 0 ? 0 : 30);
    }

    /** Créneaux à venir distincts : 9 h, 11 h, 14 h, 16 h, du lendemain aux jours suivants. */
    private LocalDateTime nextSlot() {
        int[] hours = {9, 11, 14, 16};
        int k = slot++;
        LocalDateTime day = now.plusDays(1 + k / hours.length);
        if (day.getDayOfWeek() == java.time.DayOfWeek.SATURDAY) day = day.plusDays(2);
        if (day.getDayOfWeek() == java.time.DayOfWeek.SUNDAY) day = day.plusDays(1);
        return day.withHour(hours[k % hours.length]).withMinute(0);
    }

    @Override
    public void run(ApplicationArguments args) {
        Long existing = em.createQuery("select count(u) from User u where u.email like :d", Long.class)
                .setParameter("d", "%@" + DOMAIN).getSingleResult();
        if (existing > 0) {
            log.info("Données de démonstration déjà présentes ({} comptes) : rien à faire.", existing);
            return;
        }
        tx.executeWithoutResult(status -> seed());
    }

    // =================== Scénario ===================

    private void seed() {
        now = LocalDateTime.now().withSecond(0).withNano(0);
        passwordHash = passwordEncoder.encode(PASSWORD);
        em.createQuery("select r from Role r", Role.class).getResultList().forEach(r -> roles.put(r.getName(), r));

        // ---- entreprises (validées, sauf une en attente pour la démonstration de l'administration) ----
        Company sika = company("Sika Digital", "Services numériques", "11-50", "Cotonou",
                "Agence de développement web et mobile au service des PME d'Afrique de l'Ouest.",
                "Exigence, transparence, apprentissage continu.", CompanyStatus.VALIDEE);
        User ida = user("Ida", "Sossou", "ADMIN_ENTREPRISE", sika);
        User marc = user("Marc", "Hounkpè", "RECRUTEUR", sika);
        User rachida = user("Rachida", "Bio", "MANAGER", sika);

        Company agro = company("AgroNova Bénin", "Agroalimentaire", "51-200", "Parakou",
                "Transformation et distribution de produits agricoles locaux.", "Qualité, proximité, durabilité.",
                CompanyStatus.VALIDEE);
        User felicite = user("Félicité", "Adjovi", "ADMIN_ENTREPRISE", agro);
        User thomas = user("Thomas", "Ahouandjinou", "RECRUTEUR", agro);

        Company clinique = company("Clinique Lumière", "Santé", "51-200", "Porto-Novo",
                "Clinique pluridisciplinaire : médecine générale, maternité, imagerie.", "Bienveillance, rigueur.",
                CompanyStatus.VALIDEE);
        User serge = user("Serge", "Dossou", "ADMIN_ENTREPRISE", clinique);

        Company express = company("Opportunités Express", "Autre", "1-10", "Cotonou",
                "Entreprise fictive : son offre douteuse sert à montrer la modération.", null, CompanyStatus.VALIDEE);
        User express1 = user("Jean", "Express", "ADMIN_ENTREPRISE", express);

        Company batir = company("Bâtir Plus SARL", "BTP", "11-50", "Abomey-Calavi",
                "Entreprise de construction : en attente de validation par le super administrateur.", null,
                CompanyStatus.EN_ATTENTE);
        user("Patrice", "Gbaguidi", "ADMIN_ENTREPRISE", batir);

        // ---- offres ----
        String[] yesNo = {"Avez-vous au moins 2 ans d'expérience professionnelle sur ce type de poste ?"};
        Job java = job(sika, marc, rachida, "Développeur·se Java / Spring Boot", ContractType.CDI, ExperienceLevel.CONFIRME,
                RemotePolicy.HYBRIDE, "Cotonou", 450_000, 700_000, List.of("Java", "Spring Boot", "PostgreSQL", "Git"),
                "Concevoir et maintenir les API de nos applications clientes.", yesNo, 70);
        Job angular = job(sika, marc, rachida, "Développeur·se front-end Angular", ContractType.CDI, ExperienceLevel.JUNIOR,
                RemotePolicy.HYBRIDE, "Cotonou", 300_000, 450_000, List.of("Angular", "TypeScript", "HTML/CSS", "Accessibilité"),
                "Réaliser des interfaces web accessibles et rapides.", null, 55);
        Job data = job(sika, ida, null, "Stagiaire Data / Business Intelligence", ContractType.STAGE, ExperienceLevel.DEBUTANT,
                RemotePolicy.SUR_SITE, "Cotonou", 80_000, 100_000, List.of("SQL", "Excel", "Power BI", "Python"),
                "Construire les tableaux de bord de suivi de nos clients.", null, 40);
        Job devops = job(sika, ida, null, "Ingénieur·e DevOps", ContractType.CDI, ExperienceLevel.SENIOR,
                RemotePolicy.TELETRAVAIL, "Cotonou", 700_000, 1_000_000, List.of("Docker", "Linux", "CI/CD"),
                "Automatiser nos déploiements et superviser nos serveurs.", null, -1);       // brouillon
        Job compta = job(agro, thomas, null, "Comptable", ContractType.CDI, ExperienceLevel.CONFIRME, RemotePolicy.SUR_SITE,
                "Parakou", 350_000, 500_000, List.of("Comptabilité SYSCOHADA", "Sage", "Fiscalité"),
                "Tenir la comptabilité générale et préparer les déclarations fiscales.", yesNo, 80);
        Job techAgri = job(agro, thomas, null, "Technicien·ne agricole", ContractType.CDD, ExperienceLevel.JUNIOR,
                RemotePolicy.SUR_SITE, "Parakou", 180_000, 250_000, List.of("Agronomie", "Suivi de cultures", "Permis B"),
                "Accompagner les producteurs partenaires sur le terrain.", null, 60);
        Job logistique = job(agro, felicite, null, "Responsable logistique", ContractType.CDI, ExperienceLevel.SENIOR,
                RemotePolicy.SUR_SITE, "Parakou", 600_000, 850_000, List.of("Gestion de stocks", "Transport", "ERP"),
                "Piloter les flux entre les sites de production et les distributeurs.", null, 85);
        Job infirmier = job(clinique, serge, null, "Infirmier·ère diplômé·e d'État", ContractType.CDI, ExperienceLevel.CONFIRME,
                RemotePolicy.SUR_SITE, "Porto-Novo", 250_000, 350_000, List.of("Soins infirmiers", "Urgences", "Pédiatrie"),
                "Assurer les soins et le suivi des patients hospitalisés.", yesNo, 65);
        Job secretaire = job(clinique, serge, null, "Secrétaire médical·e", ContractType.CDD, ExperienceLevel.JUNIOR,
                RemotePolicy.SUR_SITE, "Porto-Novo", 150_000, 200_000, List.of("Accueil", "Planning", "Bureautique"),
                "Accueillir les patients et gérer les rendez-vous.", null, 30);
        Job douteuse = job(express, express1, null, "Gagnez 500 000 FCFA par semaine depuis chez vous !", ContractType.FREELANCE,
                ExperienceLevel.DEBUTANT, RemotePolicy.TELETRAVAIL, "Cotonou", 0, 0, List.of(),
                "Aucune compétence requise : versez simplement des frais d'inscription de 25 000 FCFA.", null, 10);

        // ---- candidats (le premier, Awa, sert au scénario de démonstration : profil complet, aucune candidature) ----
        List<CandidateProfile> candidates = new ArrayList<>();
        for (String[] c : CANDIDATES) candidates.add(candidate(c));
        CandidateProfile awa = candidates.get(0);

        // ---- candidatures, réparties sur 90 jours, à toutes les étapes : chaque offre reçoit des profils de son domaine ----
        Map<CandidateProfile, String> domainOf = new HashMap<>();
        for (int i = 0; i < CANDIDATES.length; i++) domainOf.put(candidates.get(i), CANDIDATES[i][8]);
        List<CandidateProfile> others = candidates.subList(1, candidates.size());
        record Plan(Job job, int count, int maxAge, Set<String> domains, Outcome first) {}
        List<Plan> plans = List.of(
                new Plan(java, 9, 70, Set.of("TECH"), Outcome.HIRED), new Plan(angular, 8, 55, Set.of("TECH"), Outcome.WITHDRAWN),
                new Plan(data, 6, 40, Set.of("DATA", "TECH"), Outcome.RANDOM), new Plan(compta, 7, 80, Set.of("COMPTA"), Outcome.HIRED),
                new Plan(techAgri, 5, 60, Set.of("AGRI"), Outcome.RANDOM), new Plan(logistique, 5, 85, Set.of("LOGI", "AGRI"), Outcome.HIRED),
                new Plan(infirmier, 6, 65, Set.of("SANTE"), Outcome.HIRED), new Plan(secretaire, 4, 30, Set.of("SECR", "SANTE"), Outcome.RANDOM));
        int applications = 0;
        Map<Company, List<User>> teams = Map.of(sika, List.of(marc, ida, rachida), agro, List.of(thomas, felicite),
                clinique, List.of(serge));
        for (Plan plan : plans) {
            List<CandidateProfile> pool = new ArrayList<>(others.stream().filter(c -> plan.domains().contains(domainOf.get(c))).toList());
            Collections.shuffle(pool, random);
            List<CandidateProfile> chosen = pool.subList(0, Math.min(plan.count(), pool.size()));
            for (int k = 0; k < chosen.size(); k++) {
                // le premier candidat de certaines offres a une issue imposée : statistiques toujours parlantes
                application(plan.job(), chosen.get(k), teams.get(plan.job().getCompany()), plan.maxAge(),
                        k == 0 ? plan.first() : Outcome.RANDOM);
                applications++;
            }
        }

        // ---- favoris d'Awa, vivier de Sika, signalements de l'offre douteuse ----
        saved(awa, java);
        saved(awa, angular);
        for (CandidateProfile c : others.stream().filter(c -> "TECH".equals(domainOf.get(c))).limit(4).toList()) talent(sika, marc, c);
        for (int i = 0; i < 3; i++) {
            JobReport r = new JobReport();
            r.setJob(douteuse);
            r.setReason(i == 1 ? JobReportReason.TROMPEUSE : JobReportReason.FRAUDULEUSE);
            r.setComment(i == 0 ? "Frais d'inscription demandés : arnaque probable." : null);
            r.setReporter(i == 2 ? awa.getUser() : null);
            r.setReporterIpHash("demo-" + i);
            r.setCreatedAt(now.minusDays(2 - i));
            em.persist(r);
        }
        em.flush();
        log.info("Données de démonstration chargées : 5 entreprises, 10 offres, {} candidats, {} candidatures. "
                + "Mot de passe commun : {}", candidates.size(), applications, PASSWORD);
    }

    // =================== Entreprises, comptes, offres ===================

    private Company company(String name, String sector, String size, String city, String description, String values,
                            CompanyStatus status) {
        Company c = new Company();
        c.setName(name);
        c.setSector(sector);
        c.setSize(size);
        c.setCity(city);
        c.setCountry("Bénin");
        c.setDescription(description);
        c.setCoreValues(values);
        c.setStatus(status);
        c.setStatusChangedAt(status == CompanyStatus.VALIDEE ? now.minusDays(100) : null);
        c.setCreatedAt(now.minusDays(status == CompanyStatus.VALIDEE ? 101 : 1));
        em.persist(c);
        return c;
    }

    private User user(String first, String last, String role, Company company) {
        User u = new User();
        u.setFirstName(first);
        u.setLastName(last);
        u.setEmail(slug(first) + "." + slug(last) + "@" + DOMAIN);
        u.setPasswordHash(passwordHash);
        u.setRole(roles.get(role));
        u.setCompany(company);
        u.setEmailVerified(true);
        u.setTermsAcceptedAt(now.minusDays(100));
        u.setCreatedAt(now.minusDays(company != null && company.getStatus() == CompanyStatus.EN_ATTENTE ? 1 : 100));
        em.persist(u);
        return u;
    }

    /** {@code ageDays} : publiée depuis ce nombre de jours ; négatif = brouillon. */
    private Job job(Company company, User author, User manager, String title, ContractType contract, ExperienceLevel level,
                    RemotePolicy remote, String city, int salaryMin, int salaryMax, List<String> skills, String mission,
                    String[] knockout, int ageDays) {
        Job j = new Job();
        j.setCompany(company);
        j.setCreatedBy(author);
        j.setManager(manager);
        j.setTitle(title);
        j.setDescription(company.getName() + " recrute : " + title.toLowerCase(Locale.FRENCH) + ". " + company.getDescription());
        j.setMissions("• " + mission + "\n• Travailler en équipe avec les autres services.\n• Rendre compte de son activité.");
        j.setRequiredProfile("Formation adaptée au poste, rigueur, sens du service. "
                + (skills.isEmpty() ? "" : "Compétences attendues : " + String.join(", ", skills) + "."));
        j.setBenefits("Assurance santé, formation continue, environnement de travail convivial.");
        j.setContractType(contract);
        j.setExperienceLevel(level);
        j.setRemotePolicy(remote);
        j.setCity(city);
        j.setCountry("Bénin");
        if (salaryMax > 0) {
            j.setSalaryMin(BigDecimal.valueOf(salaryMin));
            j.setSalaryMax(BigDecimal.valueOf(salaryMax));
            j.setSalaryCurrency("XOF");
        }
        j.setPositionsCount(1);
        j.setDeadline(LocalDate.now().plusDays(45));
        j.getSkills().addAll(skills);
        j.setCreatedAt(now.minusDays(Math.max(ageDays, 3) + 1));
        if (ageDays >= 0) {
            j.setStatus(JobStatus.PUBLIEE);
            j.setPublishedAt(now.minusDays(ageDays));
            j.setViewsCount(40 + random.nextInt(260));
        }
        em.persist(j);
        if (knockout != null) {
            JobQuestion q = new JobQuestion();
            q.setJob(j);
            q.setSortOrder(0);
            q.setLabel(knockout[0]);
            q.setQuestionType(QuestionType.OUI_NON);
            q.setRequired(true);
            q.setKnockout(true);
            q.setExpectedAnswer("OUI");
            em.persist(q);
            JobQuestion open = new JobQuestion();
            open.setJob(j);
            open.setSortOrder(1);
            open.setLabel("Pourquoi ce poste vous intéresse-t-il ?");
            open.setQuestionType(QuestionType.TEXTE);
            open.setRequired(false);
            em.persist(open);
        }
        em.flush();
        pipelineService.createForJob(j);
        return j;
    }

    // =================== Candidats ===================

    /** prénom, nom, ville, titre, compétences (séparées par « ; »), dernier poste, employeur, diplôme, domaine. */
    private static final String[][] CANDIDATES = {
            {"Awa", "Kouassi", "Cotonou", "Développeuse full-stack Java / Angular", "Java;Spring Boot;Angular;PostgreSQL", "Développeuse web", "Studio Wéwé", "Licence en informatique (IFRI)", "TECH"},
            {"Koffi", "Mensah", "Cotonou", "Développeur back-end", "Java;Spring Boot;Docker", "Développeur Java", "BéninSoft", "Master génie logiciel", "TECH"},
            {"Aminata", "Diallo", "Abomey-Calavi", "Intégratrice web", "HTML/CSS;Angular;TypeScript", "Intégratrice", "Agence Pixel", "Licence pro web", "TECH"},
            {"Rodrigue", "Agossou", "Cotonou", "Analyste de données", "SQL;Python;Power BI", "Analyste BI", "Banque fictive du Golfe", "Master statistiques", "DATA"},
            {"Mariam", "Soumanou", "Porto-Novo", "Infirmière", "Soins infirmiers;Urgences;Pédiatrie", "Infirmière", "Centre de santé de Ouando", "Diplôme d'État infirmier", "SANTE"},
            {"Ulrich", "Tossou", "Parakou", "Comptable", "Comptabilité SYSCOHADA;Sage;Excel", "Aide-comptable", "Cabinet Fidex", "BTS comptabilité", "COMPTA"},
            {"Chantal", "Ahyi", "Cotonou", "Secrétaire médicale", "Accueil;Planning;Bureautique", "Assistante", "Cabinet dentaire Sourire", "BTS assistanat", "SECR"},
            {"Ibrahim", "Moussa", "Parakou", "Technicien agricole", "Agronomie;Suivi de cultures;Permis B", "Technicien", "Coopérative du Borgou", "BTS agronomie", "AGRI"},
            {"Grâce", "Houngbo", "Cotonou", "Développeuse mobile", "Flutter;Angular;Firebase", "Développeuse", "Start-up Kpota", "Licence en informatique", "TECH"},
            {"Serge", "Akpovi", "Bohicon", "Responsable logistique", "Gestion de stocks;Transport;ERP", "Chef d'entrepôt", "Distribution Atlantique", "Master logistique", "LOGI"},
            {"Nadège", "Zinsou", "Cotonou", "Data analyst junior", "Excel;SQL;Power BI", "Stagiaire data", "Assurances fictives", "Licence statistiques", "DATA"},
            {"Fabrice", "Gnonlonfoun", "Cotonou", "Développeur Java", "Java;Spring Boot;Kafka;PostgreSQL", "Ingénieur logiciel", "Telco fictif", "Ingénieur informatique", "TECH"},
            {"Bénédicte", "Kiki", "Ouidah", "Comptable confirmée", "Comptabilité SYSCOHADA;Fiscalité;Sage", "Comptable", "Hôtel du Lac", "Master CCA", "COMPTA"},
            {"Yannick", "Dossa", "Cotonou", "Développeur front-end", "Angular;React;TypeScript", "Développeur front", "Agence Kanvô", "Licence informatique", "TECH"},
            {"Fatou", "Sow", "Porto-Novo", "Infirmière urgentiste", "Urgences;Soins infirmiers;Réanimation", "Infirmière", "Hôpital de zone", "Diplôme d'État infirmier", "SANTE"},
            {"Hervé", "Codjo", "Parakou", "Agronome", "Agronomie;Irrigation;Gestion de projet", "Chargé de projet", "ONG fictive Terre Verte", "Ingénieur agronome", "AGRI"},
            {"Pélagie", "Amoussou", "Cotonou", "Assistante administrative", "Accueil;Bureautique;Planning", "Réceptionniste", "Hôtel Azur", "BTS secrétariat", "SECR"},
            {"Arnaud", "Hessou", "Cotonou", "Ingénieur DevOps", "Docker;Linux;CI/CD;Java", "Administrateur système", "Hébergeur fictif", "Master réseaux", "TECH"},
            {"Rokia", "Traoré", "Abomey-Calavi", "Étudiante en data", "Python;SQL;Excel", "Stagiaire", "Laboratoire universitaire", "Licence mathématiques", "DATA"},
            {"Gildas", "Sagbo", "Parakou", "Logisticien", "Transport;Gestion de stocks;Excel", "Agent logistique", "Transports du Nord", "BTS logistique", "LOGI"},
            {"Edwige", "Fagla", "Porto-Novo", "Aide-soignante", "Soins infirmiers;Pédiatrie", "Aide-soignante", "Maternité fictive", "Certificat aide-soignante", "SANTE"},
            {"Landry", "Azonhiho", "Cotonou", "Développeur PHP / Java", "Java;PHP;MySQL", "Développeur", "Freelance", "Licence informatique", "TECH"},
            {"Sandrine", "Lokossou", "Cotonou", "Comptable junior", "Comptabilité SYSCOHADA;Excel", "Stagiaire comptable", "PME fictive", "Licence gestion", "COMPTA"},
            {"Marius", "Kpadé", "Djougou", "Technicien agricole", "Suivi de cultures;Agronomie", "Agent de terrain", "Projet rural fictif", "BTS agriculture", "AGRI"},
            {"Inès", "Adjaho", "Cotonou", "UX/UI designer", "Figma;Accessibilité;HTML/CSS", "Designer", "Agence Pixel", "Licence design numérique", "TECH"},
            {"Kevin", "Hounsa", "Cotonou", "Développeur Java junior", "Java;Spring Boot;Git", "Stagiaire développeur", "ESN fictive", "Licence en informatique (IFRI)", "TECH"},
            {"Josiane", "Ganhoui", "Abomey-Calavi", "Développeuse Angular", "Angular;TypeScript;RxJS", "Développeuse front", "Start-up Kpota", "Master informatique", "TECH"},
            {"Elvis", "Tchibozo", "Cotonou", "Développeur full-stack", "Java;Angular;Docker", "Développeur", "Agence Kanvô", "Ingénieur informatique", "TECH"},
            {"Carine", "Adanlin", "Porto-Novo", "Intégratrice front-end", "HTML/CSS;Accessibilité;Angular", "Intégratrice", "Freelance", "Licence pro web", "TECH"},
            {"Romaric", "Dégbé", "Cotonou", "Analyste BI", "Power BI;SQL;Excel", "Contrôleur de gestion", "Distribution fictive", "Master finance", "DATA"},
            {"Sylvie", "Ayena", "Cotonou", "Data scientist junior", "Python;SQL;Machine learning", "Stagiaire data", "Laboratoire universitaire", "Master mathématiques", "DATA"},
            {"Désiré", "Houessou", "Parakou", "Comptable", "Comptabilité SYSCOHADA;Sage;Paie", "Comptable", "Coopérative fictive", "BTS comptabilité", "COMPTA"},
            {"Prisca", "Ahoyo", "Cotonou", "Assistante comptable", "Comptabilité SYSCOHADA;Excel", "Assistante comptable", "Cabinet Fidex", "Licence gestion", "COMPTA"},
            {"Achille", "Tognon", "Bohicon", "Chef comptable", "Fiscalité;Comptabilité SYSCOHADA;Audit", "Chef comptable", "Industrie fictive", "Master CCA", "COMPTA"},
            {"Boni", "Yarou", "Parakou", "Technicien agricole", "Agronomie;Suivi de cultures;Permis B", "Technicien", "Ferme pilote fictive", "BTS agronomie", "AGRI"},
            {"Safiatou", "Orou", "Nikki", "Conseillère agricole", "Agronomie;Formation des producteurs", "Animatrice rurale", "ONG fictive Terre Verte", "Licence agronomie", "AGRI"},
            {"Mathias", "Koudjo", "Parakou", "Superviseur logistique", "Transport;Gestion de stocks;ERP", "Superviseur", "Transports du Nord", "Master logistique", "LOGI"},
            {"Estelle", "Hountondji", "Cotonou", "Gestionnaire de stocks", "Gestion de stocks;Excel;ERP", "Magasinière", "Distribution Atlantique", "BTS logistique", "LOGI"},
            {"Brigitte", "Agbo", "Porto-Novo", "Infirmière", "Soins infirmiers;Pédiatrie", "Infirmière", "Maternité fictive", "Diplôme d'État infirmier", "SANTE"},
            {"Raoul", "Fadonougbo", "Cotonou", "Infirmier", "Soins infirmiers;Urgences", "Infirmier", "Hôpital de zone", "Diplôme d'État infirmier", "SANTE"},
            {"Clarisse", "Dansou", "Porto-Novo", "Infirmière", "Soins infirmiers;Réanimation", "Infirmière", "Clinique fictive du Lac", "Diplôme d'État infirmier", "SANTE"},
            {"Noëlie", "Avocè", "Porto-Novo", "Secrétaire médicale", "Accueil;Planning;Bureautique", "Secrétaire", "Cabinet médical fictif", "BTS assistanat", "SECR"},
            {"Judith", "Sènou", "Cotonou", "Assistante de direction", "Bureautique;Planning;Accueil", "Assistante", "PME fictive", "BTS secrétariat", "SECR"},
    };

    private CandidateProfile candidate(String[] c) {
        User u = user(c[0], c[1], "CANDIDAT", null);
        u.setCreatedAt(now.minusDays(95));
        CandidateProfile p = new CandidateProfile();
        p.setUser(u);
        p.setFirstName(c[0]);
        p.setLastName(c[1]);
        p.setCity(c[2]);
        p.setCountry("Bénin");
        p.setHeadline(c[3]);
        p.setPhone("+229 01 " + (90 + random.nextInt(10)) + " " + (10 + random.nextInt(89)) + " " + (10 + random.nextInt(89)) + " " + (10 + random.nextInt(89)));
        p.setSummary("Profil de démonstration (personne fictive). " + c[3] + " basé·e à " + c[2] + ", motivé·e et disponible rapidement.");
        p.setVisibility(ProfileVisibility.ENTREPRISES_POSTULEES);
        p.setBirthDate(LocalDate.of(1990 + random.nextInt(10), 1 + random.nextInt(12), 1 + random.nextInt(28)));
        p.setCreatedAt(now.minusDays(95));
        em.persist(p);

        String[] skills = c[4].split(";");
        for (int i = 0; i < skills.length; i++) {
            Skill s = new Skill();
            s.setProfile(p);
            s.setName(skills[i]);
            s.setLevel(SkillLevel.values()[Math.min(3, 1 + (i == 0 ? 2 : random.nextInt(3)))]);
            em.persist(s);
        }
        Experience x = new Experience();
        x.setProfile(p);
        x.setJobTitle(c[5]);
        x.setCompanyName(c[6]);
        x.setLocation(c[2]);
        x.setStartDate(LocalDate.now().minusYears(1 + random.nextInt(4)).withDayOfMonth(1));
        x.setCurrentJob(random.nextBoolean());
        if (!x.isCurrentJob()) x.setEndDate(LocalDate.now().minusMonths(1 + random.nextInt(6)).withDayOfMonth(1));
        x.setDescription("Missions principales : " + c[4].replace(";", ", ") + ".");
        em.persist(x);
        Education ed = new Education();
        ed.setProfile(p);
        ed.setDegree(c[7]);
        ed.setInstitution(c[7].contains("IFRI") ? "IFRI, Université d'Abomey-Calavi" : "Université d'Abomey-Calavi");
        ed.setStartDate(LocalDate.of(2012 + random.nextInt(6), 10, 1));
        ed.setEndDate(ed.getStartDate().plusYears(3));
        em.persist(ed);
        for (String[] l : new String[][]{{"Français", "NATIF"}, {"Anglais", random.nextBoolean() ? "B2" : "B1"}}) {
            Language lang = new Language();
            lang.setProfile(p);
            lang.setName(l[0]);
            lang.setLevel(LanguageLevel.valueOf(l[1]));
            em.persist(lang);
        }
        Document cv = new Document();
        cv.setProfile(p);
        cv.setDocType(DocumentType.CV);
        cv.setOriginalName("CV-" + c[0] + "-" + c[1] + ".pdf");
        cv.setStoredName(storage.storeBytes(cvPdf(c), "documents", FileKind.PDF));
        cv.setContentType("application/pdf");
        cv.setSizeBytes(2_000);
        cv.setDefaultDocument(true);
        cv.setUploadedAt(now.minusDays(94));
        em.persist(cv);
        return p;
    }

    // =================== Candidatures ===================

    private static final String[] TAGS = {"Prioritaire", "Bilingue", "À recontacter", "Disponible immédiatement"};
    private static final String[] NOTES = {
            "Bon échange au téléphone, très motivé·e.", "Expérience solide, prétentions salariales à vérifier.",
            "Profil intéressant mais un peu junior pour le poste.", "À comparer avec les autres finalistes."};

    private enum Outcome { RANDOM, HIRED, WITHDRAWN }

    /** Candidature reçue il y a 1 à {@code maxAge} jours, menée jusqu'à une étape tirée au sort (ou imposée). */
    private void application(Job job, CandidateProfile c, List<User> team, int maxAge, Outcome outcome) {
        List<PipelineStage> stages = em.createQuery(
                        "select s from PipelineStage s where s.job.id = :j order by s.sortOrder", PipelineStage.class)
                .setParameter("j", job.getId()).getResultList();
        int age = outcome == Outcome.HIRED ? maxAge - 2 - random.nextInt(6) : 1 + random.nextInt(Math.max(2, maxAge - 1));
        LocalDateTime applied = now.minusDays(age).withHour(8 + random.nextInt(10)).withMinute(random.nextInt(60));

        Application a = new Application();
        a.setJob(job);
        a.setCandidate(c);
        a.setSource(random.nextInt(10) < 7 ? ApplicationSource.PLATEFORME
                : List.of(ApplicationSource.COOPTATION, ApplicationSource.RESEAUX_SOCIAUX, ApplicationSource.MANUEL).get(random.nextInt(3)));
        a.setCoverLetter("Madame, Monsieur,\n\nJe vous propose ma candidature au poste « " + job.getTitle()
                + " ». Mon expérience me permettra d'être rapidement opérationnel·le.\n\nCordialement,\n" + c.getFirstName() + " " + c.getLastName());
        a.setConsentAt(applied);
        a.setAppliedAt(applied);
        a.setStage(stages.get(0));
        a.setStatus(ApplicationStatus.RECUE);
        em.persist(a);

        // pièces : copie du CV, réponses aux questions
        ApplicationDocument d = new ApplicationDocument();
        d.setApplication(a);
        d.setKind(ApplicationDocumentKind.CV);
        d.setOriginalName("CV-" + c.getFirstName() + "-" + c.getLastName() + ".pdf");
        d.setStoredName(storage.storeBytes(cvPdf(new String[]{c.getFirstName(), c.getLastName(), c.getCity(), c.getHeadline(), "", "", "", ""}),
                "applications", FileKind.PDF));
        d.setContentType("application/pdf");
        d.setSizeBytes(2_000);
        d.setCreatedAt(applied);
        em.persist(d);
        boolean knockoutFailed = false;
        for (JobQuestion q : em.createQuery("select q from JobQuestion q where q.job.id = :j order by q.sortOrder", JobQuestion.class)
                .setParameter("j", job.getId()).getResultList()) {
            ApplicationAnswer ans = new ApplicationAnswer();
            ans.setApplication(a);
            ans.setQuestion(q);
            ans.setSortOrder(q.getSortOrder());
            ans.setQuestionLabel(q.getLabel());
            ans.setQuestionType(q.getQuestionType());
            if (q.isKnockout()) {
                boolean no = outcome == Outcome.RANDOM && random.nextInt(8) == 0;
                ans.setAnswerText(no ? "NON" : "OUI");
                ans.setKnockoutFailed(no);
                knockoutFailed |= no;
            } else {
                ans.setAnswerText("Le poste correspond à mon projet professionnel et à mes compétences.");
            }
            em.persist(ans);
        }
        a.setKnockoutFlagged(knockoutFailed);

        // étape atteinte : 0 nouvelle … 6 proposition, 7 embauché, 8 rejeté ; plus loin si la candidature est ancienne
        int roll = random.nextInt(100);
        int target = roll < 28 ? 0 : roll < 46 ? 1 : roll < 56 ? 2 : roll < 64 ? 4 : roll < 70 ? 5 : roll < 74 ? 6
                : roll < 82 ? 7 : 8;
        if (knockoutFailed) target = 8;
        if (target == 7 && age < 15) target = 6;                       // une embauche prend du temps
        if (target >= 2 && target <= 6 && age < target * 4) target = Math.max(1, age / 4);   // environ 4 jours par étape
        if (outcome == Outcome.HIRED) target = 7;
        if (outcome == Outcome.WITHDRAWN) target = 1;
        boolean withdrawn = outcome == Outcome.WITHDRAWN || (target <= 2 && random.nextInt(14) == 0);

        LocalDateTime t = applied;
        int steps = target == 8 ? 1 + random.nextInt(3) : Math.min(target, 7);
        List<PipelineStage> path = new ArrayList<>();
        for (int i = 1; i <= steps && i < stages.size(); i++) path.add(stages.get(target == 7 && i == steps ? 7 : i));
        if (target == 8) path.add(stages.get(8));
        // un recrutement dure 18 à 40 jours : les étapes ne s'étalent pas jusqu'à aujourd'hui
        long span = Math.min(ChronoUnit.HOURS.between(applied, now.minusHours(2)), (18L + random.nextInt(23)) * 24);
        User recruiter = team.get(0);
        List<LocalDateTime> times = new ArrayList<>();
        for (int i = 0; i < path.size(); i++) times.add(applied.plusHours(Math.max(1, span * (i + 1) / (path.size() + 1))));
        for (int i = 0; i < path.size(); i++) {
            PipelineStage to = path.get(i);
            LocalDateTime when = times.get(i);
            ApplicationStatus from = a.getStatus();
            ApplicationStatus status = switch (to.getKind()) {
                case EMBAUCHE -> ApplicationStatus.EMBAUCHEE;
                case REJET -> ApplicationStatus.REJETEE;
                default -> ApplicationStatus.EN_COURS;
            };
            history(a, a.getStage(), to, from, status, recruiter, when,
                    status == ApplicationStatus.REJETEE ? (knockoutFailed ? "Question éliminatoire" : "Profil moins adapté que d'autres") : null);
            a.setStage(to);
            a.setStatus(status);
            t = when;
            if (to.getName().startsWith("Entretien") && status == ApplicationStatus.EN_COURS) {
                boolean current = i == path.size() - 1;
                // étape en cours : entretien à venir (créneaux distincts) ; étape passée : entretien entre deux étapes
                LocalDateTime next = current ? now : times.get(i + 1);
                LocalDateTime start = current ? nextSlot()
                        : workingHours(when.plusMinutes(Math.max(30, ChronoUnit.MINUTES.between(when, next) / 2)));
                interview(a, team, start, current, to.getName());
            }
        }
        if (withdrawn) {
            LocalDateTime when = t.plusHours(Math.max(1, ChronoUnit.HOURS.between(t, now) / 2));
            history(a, a.getStage(), stages.get(8), a.getStatus(), ApplicationStatus.RETIREE, c.getUser(), when,
                    "Candidature retirée par le candidat");
            a.setStage(stages.get(8));
            a.setStatus(ApplicationStatus.RETIREE);
            a.setWithdrawnAt(when);
        }

        // tri rapide, notes internes, messages, évaluations des finalistes
        if (target >= 1 && !withdrawn) a.setRating((short) (2 + random.nextInt(4)));
        if (random.nextInt(4) == 0) a.getTags().add(TAGS[random.nextInt(TAGS.length)]);
        if (target >= 1 && random.nextBoolean()) note(a, recruiter, NOTES[random.nextInt(NOTES.length)], applied.plusDays(1));
        if (target >= 2 && random.nextBoolean()) {
            message(a, recruiter, MessageSide.ENTREPRISE, "Bonjour " + c.getFirstName()
                    + ", merci pour votre candidature. Pourriez-vous nous indiquer vos disponibilités pour un échange ?", applied.plusDays(1));
            message(a, c.getUser(), MessageSide.CANDIDAT, "Bonjour, merci pour votre retour. Je suis disponible en semaine, à partir de 10 h.",
                    applied.plusDays(1).plusHours(3));
        }
        if (target >= 5 && target <= 7) {
            List<BigDecimal> scores = new ArrayList<>();
            for (User evaluator : team.subList(0, Math.min(2, team.size()))) scores.add(evaluation(a, evaluator, t.minusHours(2)));
            a.setScore(scores.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                    .divide(BigDecimal.valueOf(scores.size()), 2, RoundingMode.HALF_UP));
        }
        a.setUpdatedAt(a.getWithdrawnAt() != null ? a.getWithdrawnAt() : t);
    }

    private void history(Application a, PipelineStage from, PipelineStage to, ApplicationStatus fromStatus,
                         ApplicationStatus toStatus, User author, LocalDateTime when, String reason) {
        ApplicationHistory h = new ApplicationHistory();
        h.setApplication(a);
        h.setFromStageName(from == null ? null : from.getName());
        h.setToStageName(to.getName());
        h.setFromStatus(fromStatus);
        h.setToStatus(toStatus);
        h.setAuthor(author);
        h.setReason(reason);
        if (toStatus == ApplicationStatus.REJETEE) {
            h.setCandidateMessage("Après une étude attentive de votre dossier, nous ne donnerons pas suite à votre candidature. "
                    + "Nous vous souhaitons pleine réussite dans vos recherches.");
        }
        h.setCreatedAt(when);
        em.persist(h);
    }

    private void interview(Application a, List<User> team, LocalDateTime start, boolean upcoming, String stage) {
        Interview i = new Interview();
        i.setApplication(a);
        boolean visio = random.nextBoolean();
        i.setInterviewType(stage.contains("téléphonique") ? InterviewType.TELEPHONE : visio ? InterviewType.VISIO : InterviewType.PRESENTIEL);
        i.setStartsAt(start);
        i.setDurationMinutes(stage.contains("téléphonique") ? 30 : 45);
        i.setEndsAt(start.plusMinutes(i.getDurationMinutes()));
        if (i.getInterviewType() == InterviewType.VISIO) i.setMeetingUrl("https://visio.example.org/demo-" + random.nextInt(10_000));
        if (i.getInterviewType() == InterviewType.PRESENTIEL) i.setLocation("Siège de " + a.getJob().getCompany().getName() + ", " + a.getJob().getCity());
        i.getParticipants().addAll(team.subList(0, Math.min(2, team.size())));   // recruteur et administrateur
        i.setCreatedBy(team.get(0));
        i.setCandidateResponse(InterviewResponse.ACCEPTE);
        i.setRespondedAt(start.minusDays(1));
        i.setStatus(upcoming ? InterviewStatus.CONFIRME : InterviewStatus.REALISE);
        // aucun rappel ne doit partir vers les adresses fictives
        i.setReminder24hSentAt(now);
        i.setReminder1hSentAt(now);
        em.persist(i);
    }

    private BigDecimal evaluation(Application a, User evaluator, LocalDateTime when) {
        EvaluationTemplate template = evaluationTemplates.activeOrDefault(
                new Actor(evaluator.getId(), a.getJob().getCompany().getId(), evaluator.getRole().getName()), null);
        Evaluation e = new Evaluation();
        e.setApplication(a);
        e.setTemplate(template);
        e.setEvaluator(evaluator);
        long weighted = 0, weights = 0;
        for (EvaluationCriterion cr : template.getCriteria()) {
            EvaluationScore s = new EvaluationScore();
            s.setEvaluation(e);
            s.setCriterion(cr);
            s.setLabel(cr.getLabel());
            s.setWeight(cr.getWeight());
            s.setSortOrder(cr.getSortOrder());
            s.setScore((short) (3 + random.nextInt(3)));
            weighted += (long) s.getWeight() * s.getScore();
            weights += s.getWeight();
            e.getScores().add(s);
        }
        BigDecimal score = BigDecimal.valueOf(weighted * 20).divide(BigDecimal.valueOf(Math.max(1, weights)), 2, RoundingMode.HALF_UP);
        e.setScore(score);
        e.setOpinion(score.compareTo(BigDecimal.valueOf(80)) >= 0 ? InterviewOpinion.TRES_FAVORABLE : InterviewOpinion.FAVORABLE);
        e.setComment("Évaluation de démonstration.");
        e.setStatus(EvaluationStatus.SOUMISE);
        e.setSubmittedAt(when);
        e.setCreatedAt(when.minusHours(1));
        e.setUpdatedAt(when);
        em.persist(e);
        return score;
    }

    private void note(Application a, User author, String content, LocalDateTime when) {
        ApplicationNote n = new ApplicationNote();
        n.setApplication(a);
        n.setAuthor(author);
        n.setContent(content);
        n.setCreatedAt(when);
        n.setUpdatedAt(when);
        em.persist(n);
    }

    private void message(Application a, User sender, MessageSide side, String body, LocalDateTime when) {
        ApplicationMessage m = new ApplicationMessage();
        m.setApplication(a);
        m.setSender(sender);
        m.setSenderSide(side);
        m.setBody(body);
        m.setCreatedAt(when);
        m.setReadAt(when.plusHours(1));
        em.persist(m);
    }

    private void saved(CandidateProfile c, Job j) {
        SavedJob s = new SavedJob();
        s.setCandidate(c);
        s.setJob(j);
        em.persist(s);
    }

    private void talent(Company company, User by, CandidateProfile c) {
        TalentPoolEntry t = new TalentPoolEntry();
        t.setCompany(company);
        t.setCandidate(c);
        t.setAddedBy(by);
        t.setNote("Profil à garder en tête pour de futurs postes.");
        t.getTags().add("Vivier démo");
        t.setAddedAt(now.minusDays(10));
        t.setLastActivityAt(now.minusDays(10));
        t.setExpiresAt(now.plusMonths(24));
        em.persist(t);
    }

    // =================== Outils ===================

    /** CV d'une page, généré : nom, titre, ville, compétences, expérience, formation. */
    private static byte[] cvPdf(String[] c) {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream s = new PDPageContentStream(doc, page)) {
                float y = 780;
                s.beginText();
                s.setFont(PDType1Font.HELVETICA_BOLD, 20);
                s.newLineAtOffset(60, y);
                s.showText(ascii(c[0] + " " + c[1]));
                s.setFont(PDType1Font.HELVETICA, 13);
                s.newLineAtOffset(0, -26);
                s.showText(ascii(c[3]));
                s.newLineAtOffset(0, -18);
                s.showText(ascii(c[2] + ", Benin - CV de demonstration (personne fictive)"));
                if (!c[4].isEmpty()) {
                    s.setFont(PDType1Font.HELVETICA_BOLD, 13);
                    s.newLineAtOffset(0, -36);
                    s.showText("Competences");
                    s.setFont(PDType1Font.HELVETICA, 12);
                    s.newLineAtOffset(0, -18);
                    s.showText(ascii(c[4].replace(";", " - ")));
                    s.setFont(PDType1Font.HELVETICA_BOLD, 13);
                    s.newLineAtOffset(0, -32);
                    s.showText("Experience");
                    s.setFont(PDType1Font.HELVETICA, 12);
                    s.newLineAtOffset(0, -18);
                    s.showText(ascii(c[5] + " - " + c[6]));
                    s.setFont(PDType1Font.HELVETICA_BOLD, 13);
                    s.newLineAtOffset(0, -32);
                    s.showText("Formation");
                    s.setFont(PDType1Font.HELVETICA, 12);
                    s.newLineAtOffset(0, -18);
                    s.showText(ascii(c[7]));
                }
                s.endText();
            }
            doc.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("CV de démonstration impossible à générer", e);
        }
    }

    /** Les polices standard du PDF ne couvrent pas tous les caractères : accents retirés, « · » remplacé. */
    private static String ascii(String s) {
        return java.text.Normalizer.normalize(s.replace("·", "."), java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").replaceAll("[^\\x20-\\x7E]", "");
    }

    private static String slug(String s) {
        return ascii(s).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }
}
