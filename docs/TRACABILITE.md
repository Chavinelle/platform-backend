# Traçabilité : cahier des charges → code → tests

Correspondance entre le dossier de conception (modules M1 à M14, règles de gestion RG1 à RG10) et la réalisation.
Chemins du backend relatifs à `src/main/java/platform/`, tests de bout en bout dans `tests-e2e/`, tests unitaires dans
`src/test/java/platform/`.

Légende : ✅ réalisé · ◐ réalisé en partie · ✗ non réalisé · (opt.) fonctionnalité marquée « optionnelle » dans le cahier des charges.

## Règles de gestion

Chaque règle est vérifiée automatiquement ; `test_13_regles_gestion` les reprend toutes les dix.

| Règle | Énoncé | Mise en œuvre | Vérification |
|---|---|---|---|
| RG1 | Une seule candidature par offre | `ApplicationService.apply` (409) + contrainte `UNIQUE (job_id, candidate_id)` ; ajout manuel : `ManualApplicationService` | `test_13` |
| RG2 | Plus de candidature après la date limite ou la clôture | `PublicJobVisibility` (offre ouverte), `JobExpirationScheduler` (clôture automatique) | `test_13` |
| RG3 | Seuls les membres de l'entreprise voient ses candidatures | `RecruiterApplicationService.findApplication` (404 hors entreprise), manager limité à ses offres | `test_10` (182 endpoints, entreprise B contre A), `test_13` |
| RG4 | Entreprise validée par le super administrateur avant de publier | `AdminCompanyService`, `JobService.changeStatus`, `PublicJobVisibility` | `test_05`, `test_13` |
| RG5 | Tout changement de statut est historisé (auteur, date, motif) | `ApplicationStageService` → `application_history` | `test_13`, `test_07` (journal d'audit) |
| RG6 | Le rejet envoie une notification (modèle personnalisable) | `ApplicationStageService`, `RejectionMessageService`, `EmailTemplateService` | `test_01`, `test_13`, `EmailTemplateServiceTest` |
| RG7 | Les notes internes ne sont jamais visibles du candidat | DTO séparés côté candidat (`MyApplicationDetail`, `CandidateDashboard`) sans champ interne | `test_03`, `test_13` |
| RG8 | Données supprimées ou anonymisées à la demande ou après la durée de conservation | `AccountErasureService` (à la demande) ; `TalentPoolExpiryScheduler` (24 mois), `AuditPurgeScheduler` (12 mois) | `test_12` (recherche dans toutes les tables), `test_13` |
| RG9 | Pas deux entretiens sur le même créneau pour un recruteur | `InterviewService` + `InterviewRepository.findConflicts` (409) | `test_13` |
| RG10 | Un évaluateur ne voit les autres notes qu'après avoir soumis la sienne | `EvaluationService.othersVisible`, appliquée aussi à la liste, à la comparaison et aux comptes rendus | `test_13`, `EvaluationRulesTest` (11 cas) |

**Limite de RG8** : la conservation est automatique pour le vivier et le journal d'audit ; les comptes candidats
inactifs ne sont pas encore anonymisés automatiquement après une durée légale (l'effacement se fait à la demande).

## Modules

### M1 – Authentification et gestion des comptes
| Fonctionnalité | État | Où |
|---|---|---|
| Inscription candidat et entreprise, conditions d'utilisation obligatoires | ✅ | `AuthService` · `test_01`, `test_09` |
| Vérification de l'e-mail par code | ✅ | `VerificationService` |
| Connexion JWT, déconnexion | ✅ | `JwtService`, `AuthController` · `JwtServiceTest` |
| Mot de passe oublié et réinitialisation | ✅ | `VerificationService` |
| Changement du mot de passe depuis le profil | ✗ | (seule la réinitialisation par code existe) |
| Rôles : candidat, recruteur, manager, admin entreprise, super admin | ✅ | `SecurityConfig`, `Actor` · `test_10` |
| Verrouillage après plusieurs échecs, limite de débit | ✅ | `AuthService`, `AuthRateLimitFilter` · `AuthRateLimitFilterTest`, `test_10 --strict` |
| Suppression ou désactivation du compte | ✅ | `AccountErasureService`, `AdminUserService` · `test_12` |
| (opt.) Google / LinkedIn, double authentification | ✗ | |

### M2 – Espace candidat
| Fonctionnalité | État | Où |
|---|---|---|
| Profil : coordonnées, résumé, compétences, langues, expériences, formations, liens, préférences | ✅ | `CandidateProfileService`, `ProfileSectionService` |
| Barre de complétion, visibilité du profil (3 niveaux) | ✅ | `ProfileCompletionService` |
| Documents : plusieurs CV et un CV par défaut, type et taille contrôlés | ✅ | `DocumentService`, `storage/FileValidator` |
| Recherche d'offres : mots-clés, filtres, tri, pagination, détail | ✅ | `PublicJobService` |
| Favoris, partage d'une offre | ✅ | `SavedJobService`, page `job-detail` |
| Alertes emploi par e-mail | ✗ | (table prévue, fonctionnalité non développée) |
| Candidature avec questions de présélection, accusé de réception | ✅ | `ApplicationService` · `test_01`, `test_13` |
| Mes candidatures : statut, historique, retrait | ✅ | `MyApplicationService` |
| Réponse aux entretiens (accepter, refuser, autre créneau) | ✅ | `CandidateInterviewService` |
| Tests en ligne, notifications | ✅ | `PublicTestService`, `NotificationService` |
| (opt.) Antivirus, générateur de CV | ✗ | |

### M3 – Gestion de l'entreprise
| Fonctionnalité | État | Où |
|---|---|---|
| Profil public : logo, bannière, description, valeurs, réseaux ; page listant les offres | ✅ | `CompanyProfileService`, `PublicCompanyService` |
| Invitation de collaborateurs et rôles | ✅ | `InvitationService`, `TeamService` |
| Départements | ✅ | `DepartmentService` |
| Journal d'activité de l'équipe | ◐ | Journal d'audit des actions sensibles, consultable par le super administrateur seulement |
| (opt.) Page carrière personnalisée | ✗ | |

### M4 – Offres d'emploi
| Fonctionnalité | État | Où |
|---|---|---|
| Création complète, questions de présélection (éliminatoires ou non) | ✅ | `JobService`, `JobQuestionService` |
| Pipeline propre à chaque offre | ✅ | `PipelineService` |
| Statuts : brouillon, en attente, publiée, suspendue, clôturée, pourvue, archivée | ✅ | `JobWorkflow` |
| Duplication, modèles d'offres | ✅ | `JobDuplicationService` |
| (opt.) Circuit de validation interne (le manager soumet, l'admin publie) | ✅ | `JobService.mayChange` |
| Publication planifiée, expiration automatique | ✅ | `JobService`, `JobExpirationScheduler` |
| Manager et évaluateurs associés à l'offre | ✅ | `Job.manager`, `Job.evaluators` |
| Compteurs : vues, candidatures | ✅ | `JobViewService` (vues dédoublonnées) |

### M5 – Candidatures côté recruteur
| Fonctionnalité | État | Où |
|---|---|---|
| Liste par offre : recherche, filtres, tri | ✅ | `RecruiterApplicationService` |
| Fiche candidat : profil, aperçu du CV, réponses, historique, notes, évaluations | ✅ | page `application-detail` |
| Kanban avec glisser-déposer | ✅ | page `job-board` (Angular CDK) |
| Actions groupées : déplacer, rejeter, message à plusieurs candidats | ✅ | `ApplicationStageService`, `ApplicationMessageService` |
| Étoiles, étiquettes, notes privées avec mentions @ | ✅ | `ApplicationTriageService`, `ApplicationNoteService` |
| Ajout manuel d'un candidat, détection des doublons (par e-mail) | ✅ | `ManualApplicationService` |
| Comparaison côte à côte | ✅ | `ApplicationComparisonService` |
| Motif de rejet et message type | ✅ | `RejectionMessageService` |
| Export CSV, Excel, PDF | ✅ | `ApplicationExportService`, `StatsReportService` · `test_04` |
| (opt.) Analyse automatique des CV, score de correspondance | ✗ | |

### M6 – Pipeline
| Fonctionnalité | État | Où |
|---|---|---|
| Pipeline par défaut des 9 étapes, modifiable (ajout, renommage, ordre, suppression) | ✅ | `PipelineService` |
| Historique horodaté de chaque changement | ✅ | RG5 |
| Alerte sur les candidats bloqués dans une étape | ✗ | |
| (opt.) Actions automatiques à l'entrée d'une étape | ✗ | |

### M7 – Entretiens
| Fonctionnalité | État | Où |
|---|---|---|
| Création (téléphone, visio, présentiel), participants | ✅ | `InterviewService` |
| Proposition de plusieurs créneaux par le recruteur | ◐ | Le candidat peut proposer un autre créneau ; le recruteur en propose un à la fois |
| Détection des conflits d'agenda | ✅ | RG9 |
| Calendrier jour, semaine, mois | ✅ | `InterviewCalendarService`, page `company-calendar` |
| Invitations, rappels 24 h et 1 h, fichier .ics | ✅ | `InterviewMailer`, `IcsCalendar`, `InterviewReminderService` · `test_11` |
| Report et annulation avec notification de tous | ✅ | `InterviewService` |
| Grille d'évaluation et compte rendu | ✅ | `InterviewReportService`, `EvaluationService` |
| (opt.) Intégration Meet, Zoom, Teams | ✗ | |

### M8 – Évaluation et tests
| Fonctionnalité | État | Où |
|---|---|---|
| Grilles pondérées, évaluation indépendante, moyenne, avis final | ✅ | `EvaluationTemplateService`, `EvaluationService` · `EvaluationRulesTest` |
| Banque de questions (QCM, texte, code), tests en ligne | ✅ | `TestQuestionService`, `OnlineTestService` |
| Minuteur, date limite, correction automatique des QCM | ✅ | `TestGrading`, `TestAttemptScheduler` · `TestGradingTest` |
| Lien unique et sécurisé (empreinte seulement) | ✅ | `TestAttemptService`, `SecureTokens` |
| Résultats sur la fiche candidat | ✅ | page `tests-panel` |
| (opt.) Vérification de références | ✗ | |

### M9 – Communication et notifications
| Fonctionnalité | État | Où |
|---|---|---|
| Messagerie liée à la candidature | ✅ | `ApplicationMessageService` |
| Modèles d'e-mails avec variables | ✅ | `EmailTemplateService` · `EmailTemplateServiceTest` |
| E-mails automatiques (compte, accusé, convocation, rejet) | ✅ | `NotificationService`, `InterviewMailer` |
| Notifications dans l'application, compteur de non-lus | ✅ | `NotificationInboxService` |
| Préférences par utilisateur | ✅ | `NotificationPreferenceService` |
| (opt.) SMS, WhatsApp, temps réel (WebSocket) | ✗ | Compteur actualisé périodiquement |

### M10 – Vivier de talents
| Fonctionnalité | État | Où |
|---|---|---|
| Ajout de profils, listes, étiquettes, recherche par compétences | ✅ | `TalentPoolService` · `test_08` |
| Proposition d'une nouvelle offre | ✅ | `TalentPoolService` |
| Durée de conservation (24 mois), information et retrait du candidat | ✅ | `TalentPoolExpiryScheduler` |

### M11 – Tableaux de bord et statistiques
| Fonctionnalité | État | Où |
|---|---|---|
| Recruteur : indicateurs, entonnoir, délai d'embauche, sources, conversion par étape et par offre, courbe par période | ✅ | `RecruitmentStatsService` · `RecruitmentStatsServiceTest`, `test_02` |
| Délai de réponse moyen, performance par recruteur | ✗ | |
| Exports PDF et Excel des rapports | ✅ | `StatsReportService` · `test_04` |
| Candidat : candidatures par statut, favoris, entretiens à venir | ✅ | `CandidateDashboardService` · `test_03` |
| Super administrateur : statistiques globales de la plateforme | ✅ | `PlatformStatsService` · `test_15` |

### M12 – Administration
| Fonctionnalité | État | Où |
|---|---|---|
| Validation ou refus des entreprises (motif) | ✅ | `AdminCompanyService` · `test_05` |
| Modération des offres signalées | ✅ | `ModerationService`, `JobReportService` · `test_06` |
| Comptes : consultation, suspension, fermeture, effacement | ✅ | `AdminUserService`, `AccountErasureService` |
| Référentiels (compétences, secteurs, villes…), fusion des doublons | ✅ | `ReferentialService` · `test_11` |
| Journal d'audit protégé | ✅ | `AuditService`, migration V22 · `test_07` |
| Pages statiques (conditions, confidentialité, mentions légales) | ◐ | Pages présentes, modifiées dans le code (pas d'éditeur dans l'interface) |
| Paramètres généraux (nom, logo, e-mail d'envoi, durées) | ◐ | Par variables d'environnement, pas d'écran dédié |
| (opt.) Abonnements et paiements | ✗ | |

### M13 – Sécurité, conformité, confidentialité
| Fonctionnalité | État | Où |
|---|---|---|
| Mots de passe BCrypt ; HTTPS | ✅ | `SecurityConfig` ; HTTPS fourni par le serveur web en production |
| Contrôle d'accès par rôle, isolation entre entreprises | ✅ | RG3 · `test_10` |
| Injections, XSS, limitation du débit | ✅ | JPQL paramétré, Angular, `AuthRateLimitFilter` |
| Validation côté client et côté serveur | ✅ | Formulaires réactifs, `@Valid` |
| Fichiers stockés avec accès contrôlé | ✅ | `FileStorageService`, téléchargements par l'API |
| Consentement explicite | ✅ | Conditions à l'inscription, consentement à chaque candidature · `test_09` |
| Accès, rectification, suppression | ✅ | Profil, `AccountErasureService` · `test_12` |
| Export de ses données (portabilité) | ✗ | |
| Anonymisation automatique après la durée légale | ◐ | Voir la limite de RG8 |
| Sauvegardes régulières | ✗ | À configurer chez l'hébergeur (`pg_dump` planifié) |

### M14 – Fonctionnalités avancées (optionnelles)
| Fonctionnalité | État |
|---|---|
| Interface responsive (mobile, tablette, ordinateur) | ✅ vérifiée à 360 px et 768 px |
| API documentée (Swagger / OpenAPI) | ✅ `OpenApiConfig`, [API.md](API.md) |
| Matching, analyse de CV, recommandations, chatbot | ✗ |
| Multilingue, mode sombre, application installable (PWA) | ✗ |

## Synthèse

- **Les dix règles de gestion** sont réalisées et vérifiées automatiquement (RG8 : à la demande ; automatique pour le
  vivier et le journal d'audit).
- **Le produit minimum viable du cahier des charges** (section 10.1 : M1, M2, M3, M4, M5, M6, M7, M9, M11, M12) est
  couvert, ainsi que M8 (tests et évaluations) et M10 (vivier), présentés comme secondaires.
- **Restent à faire** : alertes emploi, changement du mot de passe depuis le profil, export des données du candidat,
  performance par recruteur, alerte sur les candidatures bloquées, anonymisation automatique
  des comptes inactifs, et les options avancées de M14. Ce sont des perspectives naturelles pour la suite du projet.
