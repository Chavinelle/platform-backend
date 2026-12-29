# Tests de bout en bout (API réelle)

Ces tests appellent l'API d'un backend réellement démarré et vérifient les parcours fonctionnels, les règles
métier (RG6, RG7, RG10…) et la sécurité (contrôle d'accès, isolation entre entreprises, limite de débit).
Ils tournent sur un **schéma de test séparé** (`platform_verif`) de la base locale : le schéma de travail
`platform` n'est jamais modifié.

| Test | Ce qui est vérifié |
|---|---|
| `test_01_parcours` | Inscription, offre, candidatures, entretien (fichier .ics), messagerie, évaluation, test en ligne, comparaison, modèles d'e-mails, rejet, préférences |
| `test_02_statistiques` | Indicateurs de recrutement et entonnoir, sur des données aux chiffres connus |
| `test_03_tableau_de_bord_candidat` | Tableau de bord du candidat, absence de toute donnée interne (RG7) |
| `test_04_exports` | Rapports Excel et PDF (onglets, nombres, caractères spéciaux) |
| `test_05_administration` | Validation, refus, suspension d'entreprises ; suspension de comptes |
| `test_06_moderation` | Signalements d'offres, retrait, levée du retrait, limite anti-abus |
| `test_07_journal_audit` | Journal d'audit, absence de mots de passe, protection en base (déclencheur) |
| `test_08_vivier` | Vivier de talents, listes, proposition, droits du candidat, isolation |
| `test_09_conditions` | Acceptation obligatoire des conditions à l'inscription |
| `test_10_securite_isolation` | 182 endpoints sans jeton → 401, mauvais rôle → 403, entreprise B et candidat B contre les données de A, limite de débit |
| `test_12_effacement` | Droit à l'effacement : par le candidat puis par l'admin ; recherche du nom, de l'e-mail et du téléphone dans **toutes les colonnes texte de toutes les tables**, fichiers sur le disque, exports, statistiques, journal d'audit |
| `test_13_regles_gestion` | Les dix règles de gestion RG1 à RG10, une par une (preuve de [docs/TRACABILITE.md](../docs/TRACABILITE.md)) |
| `test_14_session_securite` | Session glissante, verrouillage sans coupure de la session ouverte, messages de connexion neutres, sessions fermées après réinitialisation du mot de passe, notifications du candidat selon le déplacement |
| `test_15_statistiques_globales` | Statistiques globales du super administrateur : accès réservé, période, chiffres qui suivent l'activité, cohérence des totaux, aucune donnée personnelle |
| `test_11_referentiels_rappels` | Référentiels et fusion de doublons ; rappel d'entretien envoyé par la tâche planifiée (**lent**, jusqu'à 5 min) |

## Prérequis

- Java 21, Maven, Python 3.10+, PostgreSQL local (base `platform_db`) et `psql` (le chemin Windows de
  PostgreSQL 18 est trouvé automatiquement ; sinon `E2E_PSQL`).
- `src/main/resources/application-local.properties` (ignoré par git) avec au moins :
  ```
  spring.datasource.password=…
  platform.auth.jwt-secret=…   (32 caractères ou plus)
  ```
- Module Python pour lire les PDF : `pip install -r tests-e2e/requirements.txt`

## Lancer

Dans un premier terminal (Git Bash), depuis `platform-backend` :

```bash
./tests-e2e/start-backend.sh
```

Attendre `Started PlatformBackend` dans `tests-e2e/out/backend.log`, puis dans un second terminal :

```bash
python tests-e2e/run_all.py            # toute la suite
python tests-e2e/run_all.py --quick    # sans le test lent des rappels
python tests-e2e/run_all.py 08         # un seul test
```

Pour vérifier aussi la **limite de débit** réelle (20 requêtes par minute sur `/auth`), relancer le backend avec
`./tests-e2e/start-backend.sh --strict` puis `python tests-e2e/run_all.py 10`. Avec la limite haute par défaut,
cette vérification est signalée « SKIP ».

Chaque exécution crée ses propres comptes et données (suffixe aléatoire) : les tests peuvent être relancés
à volonté sans nettoyer le schéma. Pour repartir de zéro : `DROP SCHEMA platform_verif CASCADE;`.

## Fonctionnement

- Le backend est lancé en mode développement : les e-mails (codes de vérification, liens de test) sont écrits
  dans `tests-e2e/out/backend.log`, que les tests lisent.
- `start-backend.sh` crée un super administrateur de test aux identifiants aléatoires (`tests-e2e/out/superadmin.txt`).
- Quelques vérifications passent par SQL sur le schéma de test (protection du journal d'audit, doublons
  de compétences anciens, rapprochement d'un entretien pour déclencher un rappel).
- `common.py` regroupe les outils (appels HTTP, lecture du journal, SQL de test) ; `inventory.py` lit la liste des
  endpoints directement dans les contrôleurs Java, pour que le test de sécurité couvre automatiquement tout nouvel endpoint.

## Configuration (variables d'environnement)

`E2E_API`, `E2E_BACKEND_LOG`, `E2E_SCHEMA` (jamais `platform`), `E2E_DB_HOST`, `E2E_DB_PORT`, `E2E_DB_NAME`,
`E2E_DB_USER`, `E2E_DB_PASSWORD`, `E2E_PSQL`, `E2E_AUTH_LIMIT` — détail en tête de `common.py`.
