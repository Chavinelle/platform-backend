# Architecture technique

## Vue d'ensemble

```mermaid
flowchart LR
    subgraph Navigateur
        A["Application Angular 21<br/>(candidat, entreprise, admin)"]
    end
    subgraph Serveur
        W["Serveur web / proxy HTTPS<br/>sert l'application, relaie /app/**"]
        B["API Spring Boot 3.3<br/>/app/api/**"]
        S[("PostgreSQL<br/>schéma platform")]
        F[["Fichiers déposés<br/>CV, photos, logos"]]
        T["Tâches planifiées<br/>rappels, expirations, purges"]
    end
    M["Serveur SMTP<br/>(e-mails)"]
    A -- "HTTPS, JSON + jeton JWT" --> W --> B
    B -- "JPA / Flyway" --> S
    B --> F
    T --> B
    B -- "après validation de la transaction" --> M
```

Application en trois couches : une **application monopage Angular** dans le navigateur, une **API REST sans état**
(Spring Boot) et une **base relationnelle** (PostgreSQL). En production, un même domaine sert l'application et relaie
`/app/**` vers l'API : le navigateur n'appelle qu'une origine (pas de CORS, politique CSP possible).

## Backend

### Couches

| Couche | Rôle | Exemples |
|---|---|---|
| `controllers` | Routes HTTP, validation des entrées (`@Valid`), identité de l'appelant | `RecruiterApplicationController` |
| `services` | Règles de gestion, transactions, contrôle d'accès fin | `ApplicationStageService` (RG5, RG6), `EvaluationService` (RG10) |
| `repositories` | Accès aux données, requêtes **JPQL uniquement** | `InterviewRepository.findConflicts` (RG9) |
| `entities` | 43 entités JPA, alignées sur les migrations Flyway (`ddl-auto=validate`) | `Application`, `Job`, `Interview` |
| `dto` | Objets d'entrée et de sortie : l'API n'expose jamais une entité | `RecruiterApplicationDetail`, `MyApplicationDetail` |

Chaque espace a ses propres DTO : la vue du candidat (`MyApplicationDetail`) ne contient structurellement aucun champ
interne (notes, motifs, évaluations) : la règle RG7 est garantie par les types, pas seulement par un filtre.

### Modèle de données (simplifié)

```mermaid
erDiagram
    COMPANY ||--o{ USER : "membres (admin, recruteur, manager)"
    COMPANY ||--o{ JOB : publie
    COMPANY ||--o{ PIPELINE_STAGE : "modèle de pipeline"
    JOB ||--o{ PIPELINE_STAGE : "étapes de l'offre"
    JOB ||--o{ JOB_QUESTION : "questions de présélection"
    USER ||--o| CANDIDATE_PROFILE : "compte candidat"
    CANDIDATE_PROFILE ||--o{ DOCUMENT : "CV, lettres"
    CANDIDATE_PROFILE ||--o{ APPLICATION : postule
    JOB ||--o{ APPLICATION : reçoit
    APPLICATION ||--o{ APPLICATION_HISTORY : "historique (RG5)"
    APPLICATION ||--o{ APPLICATION_NOTE : "notes internes (RG7)"
    APPLICATION ||--o{ MESSAGE : messagerie
    APPLICATION ||--o{ INTERVIEW : entretiens
    APPLICATION ||--o{ EVALUATION : "évaluations (RG10)"
    APPLICATION ||--o{ TEST_ATTEMPT : "tests en ligne"
    COMPANY ||--o{ TALENT_POOL_ENTRY : vivier
    USER ||--o{ NOTIFICATION : reçoit
```

Contraintes portées par la base : une candidature par offre et par candidat (`UNIQUE (job_id, candidate_id)`, RG1),
un seul passage de test ouvert à la fois, noms uniques (grilles, listes, référentiels), et un **déclencheur qui interdit
toute modification du journal d'audit** (seule exception : la pseudonymisation de l'auteur d'un compte effacé).

### Sécurité

| Sujet | Mise en œuvre |
|---|---|
| Authentification | Jeton JWT signé (HS256, secret de 32 octets minimum, refus de démarrer sinon), API sans session (`STATELESS`) |
| Mots de passe | BCrypt ; verrouillage temporaire après plusieurs échecs ; réinitialisation par code à usage unique |
| Compte suspendu | L'état du compte est relu à chaque requête : un compte suspendu ou une entreprise suspendue est refusé dès la requête suivante |
| Autorisations | Par espace (`/api/candidate/**` → CANDIDAT, `/api/company/**` → membres, `/api/admin/**` → SUPER_ADMIN), puis par service (rôle, manager assigné, auteur) |
| Isolation (RG3) | Toute lecture passe par l'entreprise de l'appelant : une ressource d'une autre entreprise répond **404** (on ne révèle pas son existence). Vérifié sur 182 endpoints par `test_10` |
| Limitation du débit | 20 requêtes par minute, par adresse IP et par route sur `/api/auth/**` (réponse 429) |
| Fichiers | Type réel vérifié par les premiers octets (et non l'extension), taille limitée, nom aléatoire, téléchargement contrôlé par l'API |
| Liens personnels | Tests en ligne, invitations, codes : seule une **empreinte SHA-256** est conservée ; adresses IP de même (signalements, journal) |
| Injections, XSS | Requêtes paramétrées (JPQL), échappement automatique d'Angular, pas de HTML injecté |
| Erreurs | Format JSON unique, sans trace technique (`server.error.include-*=never`) |
| Journal d'audit | Connexions, décisions, exports, effacements… ; jamais de mot de passe ni de contenu de candidature |
| Secrets | Variables d'environnement ; en local, fichier ignoré par git et exclu du `.jar` |

### E-mails et notifications

Les e-mails partent **après la validation de la transaction** (`TransactionSynchronization.afterCommit`) : une action
annulée n'envoie rien. Un service central crée la notification dans l'application et décide de l'e-mail selon les
préférences de l'utilisateur (certains e-mails, comme une invitation à un entretien, ne sont pas désactivables). Les
modèles d'e-mails (accusé de réception, rejet, entretien, test) sont personnalisables par entreprise, avec des
variables vérifiées à l'enregistrement.

### Tâches planifiées

| Tâche | Fréquence | Effet |
|---|---|---|
| `InterviewReminderScheduler` | toutes les 5 min | Rappels d'entretien 24 h et 1 h avant (une seule fois chacun) |
| `TestAttemptScheduler` | toutes les 5 min | Remise automatique des tests dont le temps est écoulé |
| `JobExpirationScheduler` | chaque nuit | Clôture des offres dont la date limite est passée (RG2) |
| `TalentPoolExpiryScheduler` | chaque nuit | Retrait du vivier après 24 mois sans activité (RG8) |
| `AuditPurgeScheduler` | chaque nuit | Suppression des entrées du journal de plus de 12 mois |

### Migrations

25 migrations Flyway versionnées (`V1` à `V25`), appliquées au démarrage ; Hibernate vérifie que les entités
correspondent au schéma (`ddl-auto=validate`) et refuse de démarrer sinon.

## Frontend

| Principe | Mise en œuvre |
|---|---|
| Organisation | Composants autonomes par fonctionnalité (`features/candidate`, `company`, `admin`, `public`…), services partagés dans `core` |
| État | Signaux Angular (`signal`, `computed`), stratégie `OnPush` partout |
| Chargement | Chaque page est chargée à la demande ; chargement initial ≈ 100 ko compressés ; panneaux lourds en `@defer` |
| Sécurité | Gardes de route par rôle ; intercepteur qui ajoute le jeton et déconnecte sur 401 |
| Accessibilité | Libellés, rôles ARIA, navigation au clavier, focus géré, contrastes WCAG AA, menu mobile accessible |
| Responsive | Vérifié à 360 px et 768 px sur 35 pages : aucun débordement horizontal |
| Graphiques | Composants SVG maison (barres, colonnes, entonnoir), avec vue tableau accessible |

## Choix techniques

| Choix | Raison |
|---|---|
| Spring Boot + Angular + PostgreSQL | Pile proposée par le cahier des charges pour sa robustesse et son typage fort, très utilisée en entreprise |
| API REST sans état + JWT | Simple à faire évoluer (application mobile, intégrations), pas de session à partager entre serveurs |
| Flyway plutôt que génération du schéma | Schéma versionné, migrations relues, même base en développement et en production |
| JPQL uniquement | Indépendant du schéma choisi (`DB_SCHEMA`) et protégé contre les injections |
| E-mails après validation | Jamais d'e-mail pour une action annulée par une erreur |
| 404 plutôt que 403 hors de son entreprise | Ne pas révéler l'existence des données d'une autre entreprise |
| Effacement par anonymisation | Le candidat disparaît, mais les statistiques des entreprises restent justes |
