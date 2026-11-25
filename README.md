# Plateforme de gestion des candidatures et du recrutement

Application web de recrutement (ATS) : les entreprises publient leurs offres et mènent leurs recrutements de bout en bout
(tri des candidatures, pipeline Kanban, entretiens, évaluations, tests en ligne, statistiques) ; les candidats créent leur
profil, postulent et suivent leurs candidatures. Projet de fin d'études, IFRI (Université d'Abomey-Calavi).

| Dépôt | Contenu |
|---|---|
| `platform-backend` (ce dépôt) | API REST Spring Boot, base de données, tests, **documentation du projet** |
| `plateform-frontend` | Application Angular (interface des candidats, des entreprises et de l'administrateur) |

## Documentation

| Document | Pour qui | Contenu |
|---|---|---|
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | Développeurs, jury | Architecture, modèle de données, sécurité, choix techniques |
| [docs/MANUEL_UTILISATEUR.md](docs/MANUEL_UTILISATEUR.md) | Utilisateurs | Guide par rôle : candidat, recruteur, manager, administrateur d'entreprise, super administrateur |
| [docs/API.md](docs/API.md) | Développeurs | Les 206 endpoints, par espace et par module (généré depuis le code) |
| [docs/TRACABILITE.md](docs/TRACABILITE.md) | Jury, rapport | Modules M1–M14 et règles RG1–RG10 du cahier des charges → code et tests qui les vérifient |
| [tests-e2e/README.md](tests-e2e/README.md) | Développeurs | Tests de bout en bout sur l'API réelle |
| Swagger UI : `/app/swagger-ui.html` | Développeurs | Description interactive de l'API (en local ; fermée en production par défaut) |

## Fonctionnalités principales

- **Candidat** : profil complet (expériences, formations, compétences, langues, documents, photo), recherche d'offres avec
  filtres, favoris, candidature avec questions de présélection, suivi en temps réel, messagerie avec le recruteur,
  réponse aux invitations d'entretien (fichier .ics), tests en ligne, tableau de bord, suppression de son compte.
- **Entreprise** : profil public, équipe et rôles (admin, recruteur, manager), départements, offres (statuts, duplication,
  publication planifiée, questions éliminatoires), pipeline personnalisable, Kanban, notation et étiquettes, notes
  internes avec mentions, actions et messages groupés, comparaison de candidats, entretiens avec détection des conflits et
  rappels, grilles d'évaluation pondérées, banque de questions et tests chronométrés, modèles d'e-mails, vivier de
  talents, statistiques (entonnoir, délai d'embauche, sources) et exports Excel/PDF/CSV.
- **Super administrateur** : validation des entreprises, gestion des comptes, modération des offres signalées,
  référentiels (compétences, villes…), journal d'audit, effacement des données d'un candidat.
- **Sécurité et RGPD** : JWT, rôles, isolation stricte entre entreprises, limitation du débit, journal d'audit protégé
  en base, consentement, droit à l'effacement, durées de conservation.

## Technologies

| Couche | Choix |
|---|---|
| Frontend | Angular 21 (composants autonomes, signaux, formulaires réactifs), Angular CDK (glisser-déposer) |
| Backend | Java 21, Spring Boot 3.3 (Web, Security, Data JPA, Validation, Mail), JWT (jjwt) |
| Base de données | PostgreSQL 14 ou plus (testé avec 18), migrations Flyway (V1 à V25) |
| Documents | Apache POI (Excel), PDFBox (PDF), fichiers .ics (agenda) |
| Tests | JUnit 5 + Mockito (49 tests unitaires), Python (13 scénarios de bout en bout, plus de 360 vérifications) |

## Installation en local

Prérequis : **Java 21**, **Maven 3.9**, **Node.js 20+**, **PostgreSQL** (base `platform_db`), **Git Bash** sous Windows.

### 1. Base de données
```sql
CREATE DATABASE platform_db;
```
Les tables sont créées au premier démarrage par Flyway, dans le schéma `platform` (variable `DB_SCHEMA`).

### 2. Backend
Créer `src/main/resources/application-local.properties` (ignoré par git, exclu du `.jar`) :
```properties
spring.datasource.password=<mot de passe PostgreSQL>
platform.auth.jwt-secret=<32 caractères ou plus, aléatoires>
# e-mails écrits dans le journal au lieu d'être envoyés
platform.auth.dev-mode=true
```
Puis, depuis `platform-backend` :
```bash
SUPERADMIN_EMAIL=admin@exemple.org SUPERADMIN_PASSWORD=MotDePasse2026 mvn spring-boot:run
```
L'API écoute sur `http://localhost:8087/app/api`. Le super administrateur est créé au premier démarrage s'il n'en
existe aucun (mot de passe : 12 caractères ou plus, lettres et chiffres). En mode développement, les codes de
vérification et les liens envoyés par e-mail apparaissent dans la console.

### 3. Frontend
Depuis `plateform-frontend` :
```bash
npm install
npm start          # http://localhost:4200
```

### 4. Données de démonstration (facultatif)
Sur un schéma séparé, pour ne pas mélanger avec vos données :
```bash
SPRING_PROFILES_ACTIVE=demo DB_SCHEMA=platform_demo mvn spring-boot:run
```
Le chargement est fait une seule fois (relancer ne duplique rien) et n'envoie aucun e-mail. Personnes et entreprises
sont fictives. Mot de passe commun : **`Demo2026!`** ; adresses en `@demo.example.org` :

| Compte | Rôle | Pour montrer |
|---|---|---|
| `ida.sossou` | Administratrice de Sika Digital (numérique) | Tableau de bord, offres, Kanban, agenda, vivier |
| `marc.hounkpe` / `rachida.bio` | Recruteur / manager de Sika Digital | Droits selon le rôle, évaluations (RG10) |
| `felicite.adjovi`, `thomas.ahouandjinou` | AgroNova Bénin | Une autre entreprise (isolation des données) |
| `serge.dossou` | Clinique Lumière | Recrutement dans la santé |
| `awa.kouassi` | Candidate, profil complet, aucune candidature | Le parcours candidat en direct |
| `patrice.gbaguidi` | Bâtir Plus SARL, **en attente de validation** | La validation par le super administrateur (RG4) |

Contenu : 5 entreprises, 10 offres, 43 candidats avec CV, 49 candidatures réparties sur 90 jours à toutes les étapes,
entretiens passés et à venir, évaluations, messages, notes, vivier et une offre douteuse signalée 3 fois (modération).

## Configuration

Toutes les valeurs propres à un serveur passent par des **variables d'environnement**, listées et commentées dans
[.env.example](.env.example) (base, JWT, SMTP, URL du frontend, dossier des fichiers, super administrateur…).
Profils Spring :

| Profil | Effet |
|---|---|
| (aucun) | Développement : Swagger ouvert ; e-mails envoyés sauf `platform.auth.dev-mode=true` |
| `prod` | Vrais e-mails, Swagger fermé (sauf `API_DOCS_ENABLED=true`), adresse IP réelle derrière un proxy HTTPS |
| `demo` | Charge le jeu de données de démonstration au démarrage (combinable : `prod,demo`) |

En production, le frontend appelle l'API sur le même domaine (`/app/api`) : le serveur web sert l'application Angular
et relaie `/app/**` vers le backend. Aucun CORS n'est alors nécessaire.

## Tests

```bash
mvn test                                   # tests unitaires (sans base de données, quelques secondes)
./tests-e2e/start-backend.sh               # backend de test (schéma platform_verif, port 8099)…
python tests-e2e/run_all.py --quick        # …puis, dans un second terminal, les tests de bout en bout
```
Les tests de bout en bout n'utilisent jamais le schéma `platform` : voir [tests-e2e/README.md](tests-e2e/README.md).
Dernier passage : 49/49 tests unitaires, 334/334 vérifications de bout en bout (hors test lent des rappels).

## Organisation du code

```
src/main/java/platform/
  controllers/   38 contrôleurs REST (un par espace et par ressource)
  services/      logique métier et règles de gestion (RG1 à RG10)
  entities/      43 entités JPA            repositories/  accès aux données (JPQL uniquement)
  dto/           objets échangés par l'API (requêtes validées, réponses)
  security/      JWT, utilisateur connecté, limite de débit       configs/  sécurité, tâches planifiées, OpenAPI
  storage/       fichiers déposés (contrôle du type réel)         demo/     données de démonstration
src/main/resources/db/migration/   migrations Flyway V1 à V25
src/test/java/                     tests unitaires
tests-e2e/                         tests de bout en bout (Python)
docs/                              documentation
```

## Limites connues

- La limite de débit est gardée en mémoire : suffisante pour un serveur, à partager (Redis) au-delà.
- Le jeton est conservé dans le stockage local du navigateur : une politique CSP stricte doit être définie par le
  serveur web qui sert le frontend.
- Non réalisé : alertes emploi par e-mail, changement de mot de passe depuis le profil (seule la réinitialisation par
  code existe), export de ses données par le candidat, statistiques globales du super administrateur, fonctions
  avancées du module M14 (IA, multilingue, PWA, mode sombre). Détail dans [docs/TRACABILITE.md](docs/TRACABILITE.md).
- Les comptes créés par invitation n'enregistrent pas de date d'acceptation des conditions d'utilisation.
