# API REST : liste des endpoints

> Fichier généré par `python docs/generate_api_md.py` à partir des contrôleurs : ne pas modifier à la main.
> Détail des corps de requête et des réponses : **Swagger UI** sur `/app/swagger-ui.html`
> (désactivé en production sauf `API_DOCS_ENABLED=true`).

**210 endpoints**, tous préfixés par `/app` (contexte du serveur). Authentification : en-tête
`Authorization: Bearer <jeton>` obtenu par `POST /api/auth/login`, sauf pour les routes publiques.

| Code | Signification |
|---|---|
| 400 | Données invalides (détail par champ dans `fieldErrors`) |
| 401 | Non connecté, jeton absent, expiré ou invalide |
| 403 | Action interdite pour ce rôle |
| 404 | Introuvable, ou appartenant à une autre entreprise (on ne révèle pas son existence) |
| 409 | Conflit : doublon, ou modification faite entre-temps dans un autre onglet |
| 422 | Règle métier non respectée (ex. offre clôturée, RG2) |
| 429 | Trop de tentatives sur les routes d'authentification (20 par minute) |

## Authentification et invitations

Rôle requis : aucun (public).

| Verbe | Chemin | Module | Description |
|---|---|---|---|
| POST | `/api/auth/forgot-password` | M1 | Demander un code de réinitialisation du mot de passe par e-mail (réponse identique que le compte existe ou non) |
| POST | `/api/auth/invitations/accept` | M3 | Accepter une invitation à rejoindre une entreprise et créer son compte |
| GET | `/api/auth/invitations/{token}` | M3 | Aperçu d'une invitation (entreprise, rôle, validité) |
| POST | `/api/auth/login` | M1 | Connexion : renvoie le jeton JWT ; verrouillage temporaire après plusieurs échecs ; journalisée |
| POST | `/api/auth/logout` | M1 | Déconnexion |
| POST | `/api/auth/register/candidate` | M1 | Inscription d'un candidat (acceptation des conditions obligatoire) ; code de vérification envoyé par e-mail |
| POST | `/api/auth/register/company` | M1 | Inscription d'une entreprise et de son administrateur ; en attente de validation (RG4) |
| POST | `/api/auth/resend-verification` | M1 | Renvoyer le code de vérification de l'adresse e-mail |
| POST | `/api/auth/reset-password` | M1 | Choisir un nouveau mot de passe avec le code reçu |
| POST | `/api/auth/verify-email` | M1 | Valider l'adresse e-mail avec le code reçu |

## Public

Rôle requis : aucun (public).

| Verbe | Chemin | Module | Description |
|---|---|---|---|
| GET | `/api/public/companies/{id}` | M3 | Page publique d'une entreprise et ses offres publiées |
| GET | `/api/public/companies/{id}/banner` | M3 | Bannière publique d'une entreprise |
| GET | `/api/public/companies/{id}/logo` | M3 | Logo public d'une entreprise |
| GET | `/api/public/jobs` | M2 | Recherche d'offres publiées (mots-clés, filtres, tri, pagination) |
| GET | `/api/public/jobs/filters` | M2 | Valeurs disponibles pour les filtres de recherche |
| GET | `/api/public/jobs/{id}` | M2 | Détail public d'une offre (compte une vue) |
| POST | `/api/public/jobs/{id}/reports` | M12 | Signaler une offre (limité par adresse IP, conservée sous forme d'empreinte) |
| GET | `/api/public/referentials/{kind}` | M12 | Libellés actifs, pour les suggestions des formulaires. |
| GET | `/api/public/tests/{token}` | M8 | Consulter un test reçu par lien personnel (sans connexion) |
| PUT | `/api/public/tests/{token}/answers` | M8 | Sauvegarde automatique d'une réponse. |
| POST | `/api/public/tests/{token}/start` | M8 | Démarre le minuteur. Appelé deux fois, renvoie simplement le passage en cours. |
| POST | `/api/public/tests/{token}/submit` | M8 | Remettre le test (correction automatique des QCM) |

## Espace candidat

Rôle requis : CANDIDAT.

| Verbe | Chemin | Module | Description |
|---|---|---|---|
| POST | `/api/candidate/account/erase` | M1, M13 | Définitif : le jeton de connexion est refusé dès la requête suivante (compte désactivé). |
| GET | `/api/candidate/applications` | M2 | Mes candidatures (filtre par statut, pagination) |
| GET | `/api/candidate/applications/{id}` | M2 | Détail d'une de mes candidatures : étape, historique visible, réponses ; jamais de donnée interne (RG7) |
| GET | `/api/candidate/applications/{id}/documents/{documentId}/download` | M2 | Télécharger un document joint à ma candidature |
| GET | `/api/candidate/applications/{id}/interviews` | M2 | Entretiens de ma candidature |
| POST | `/api/candidate/applications/{id}/interviews/{interviewId}/response` | M2 | Accepter, refuser ou proposer un autre créneau. |
| GET | `/api/candidate/applications/{id}/messages` | M9 | Fil de messages avec l'entreprise (marqué comme lu) |
| POST | `/api/candidate/applications/{id}/messages` | M9 | Envoyer un message au recruteur |
| POST | `/api/candidate/applications/{id}/withdraw` | M2 | Retirer ma candidature (avant décision) |
| GET | `/api/candidate/applied-jobs/ids` | M2 | Les offres auxquelles le candidat a déjà postulé (pour afficher « Déjà postulé » dans les listes). |
| GET | `/api/candidate/dashboard` | M11 | Tableau de bord du candidat : candidatures par statut, entretiens à venir, tests à passer, messages non lus |
| GET | `/api/candidate/documents` | M2 | Mes documents (CV, lettres, diplômes…) |
| POST | `/api/candidate/documents` | M2 | Déposer un document (PDF, DOCX, images ; type et taille contrôlés) |
| DELETE | `/api/candidate/documents/{id}` | M2 | Supprimer un document |
| PUT | `/api/candidate/documents/{id}/default` | M2 | Choisir le CV par défaut |
| GET | `/api/candidate/documents/{id}/download` | M2 | Télécharger un de mes documents |
| GET | `/api/candidate/educations` | M2 | Mes formations |
| POST | `/api/candidate/educations` | M2 | Ajouter une formation |
| PUT | `/api/candidate/educations/{id}` | M2 | Modifier une formation |
| DELETE | `/api/candidate/educations/{id}` | M2 | Supprimer une formation |
| GET | `/api/candidate/experiences` | M2 | Mes expériences professionnelles |
| POST | `/api/candidate/experiences` | M2 | Ajouter une expérience |
| PUT | `/api/candidate/experiences/{id}` | M2 | Modifier une expérience |
| DELETE | `/api/candidate/experiences/{id}` | M2 | Supprimer une expérience |
| GET | `/api/candidate/interviews` | M7 | Mon agenda d'entretiens (toutes candidatures) |
| GET | `/api/candidate/jobs/{jobId}/application-form` | M2 | Formulaire de candidature : questions de présélection, documents proposés, candidature déjà envoyée ou non |
| POST | `/api/candidate/jobs/{jobId}/applications` | M2 | Postuler (une seule fois par offre, RG1 ; offre ouverte, RG2) ; accusé de réception par e-mail |
| GET | `/api/candidate/languages` | M2 | Mes langues |
| POST | `/api/candidate/languages` | M2 | Ajouter une langue |
| PUT | `/api/candidate/languages/{id}` | M2 | Modifier une langue |
| DELETE | `/api/candidate/languages/{id}` | M2 | Supprimer une langue |
| GET | `/api/candidate/profile` | M2 | Mon profil |
| PUT | `/api/candidate/profile` | M2 | Modifier mon profil (coordonnées, résumé, liens, préférences) |
| GET | `/api/candidate/profile/completion` | M2 | Taux de complétion du profil et éléments manquants |
| GET | `/api/candidate/profile/photo` | M2 | Ma photo de profil |
| PUT | `/api/candidate/profile/photo` | M2 | Déposer ma photo de profil |
| DELETE | `/api/candidate/profile/photo` | M2 | Supprimer ma photo |
| PUT | `/api/candidate/profile/visibility` | M2 | Visibilité du profil : privé, entreprises où j'ai postulé, public |
| GET | `/api/candidate/saved-jobs` | M2 | Mes offres favorites |
| GET | `/api/candidate/saved-jobs/ids` | M2 | Identifiants de mes favoris (affichage des cœurs) |
| PUT | `/api/candidate/saved-jobs/{jobId}` | M2 | Ajouter une offre aux favoris |
| DELETE | `/api/candidate/saved-jobs/{jobId}` | M2 | Retirer une offre des favoris |
| GET | `/api/candidate/skills` | M2 | Mes compétences |
| POST | `/api/candidate/skills` | M2 | Ajouter une compétence |
| PUT | `/api/candidate/skills/{id}` | M2 | Modifier une compétence |
| DELETE | `/api/candidate/skills/{id}` | M2 | Supprimer une compétence |
| GET | `/api/candidate/talent-pools` | M10 | Viviers d'entreprises où figure mon profil (je peux m'en retirer) |
| DELETE | `/api/candidate/talent-pools/{entryId}` | M10 | Le candidat se retire du vivier d'une entreprise. |

## Espace entreprise

Rôle requis : ADMIN_ENTREPRISE, RECRUTEUR, MANAGER (selon l'action).

| Verbe | Chemin | Module | Description |
|---|---|---|---|
| GET | `/api/company/application-tags` | M5 | Étiquettes déjà utilisées dans l'entreprise (suggestions à la saisie). |
| GET | `/api/company/applications/{applicationId}/evaluations` | M8 | Mes évaluations et, selon RG10, celles des autres et le score global. |
| POST | `/api/company/applications/{applicationId}/evaluations` | M8 | Commencer une évaluation (brouillon) avec une grille |
| PUT | `/api/company/applications/{applicationId}/evaluations/{evaluationId}` | M8 | Enregistrer mon brouillon d'évaluation |
| DELETE | `/api/company/applications/{applicationId}/evaluations/{evaluationId}` | M8 | Supprimer mon brouillon d'évaluation |
| POST | `/api/company/applications/{applicationId}/evaluations/{evaluationId}/submit` | M8 | Soumission définitive : toutes les notes et l'avis sont obligatoires. |
| GET | `/api/company/applications/{applicationId}/interviews` | M7 | Entretiens d'une candidature |
| POST | `/api/company/applications/{applicationId}/interviews` | M7 | 409 si un participant a déjà un entretien sur ce créneau (RG9). |
| GET | `/api/company/applications/{applicationId}/interviews/participants` | M7 | Membres que l'on peut ajouter comme participants. |
| POST | `/api/company/applications/{applicationId}/interviews/{interviewId}/cancel` | M7 | Annuler un entretien (motif interne, candidat et participants prévenus, .ics d'annulation) |
| POST | `/api/company/applications/{applicationId}/interviews/{interviewId}/outcome` | M7 | Entretien passé : réalisé ou absent (RH ou participant). |
| GET | `/api/company/applications/{applicationId}/interviews/{interviewId}/reports` | M7 | Comptes rendus visibles par l'utilisateur (RG10). |
| PUT | `/api/company/applications/{applicationId}/interviews/{interviewId}/reports/mine` | M7 | Crée ou modifie son propre compte rendu (participants, entretien réalisé). |
| PUT | `/api/company/applications/{applicationId}/interviews/{interviewId}/schedule` | M7 | 409 si l'entretien a changé depuis son affichage, ou en cas de conflit d'horaire (RG9). |
| GET | `/api/company/applications/{applicationId}/notes` | M5 | Notes internes d'une candidature (jamais visibles du candidat, RG7) |
| POST | `/api/company/applications/{applicationId}/notes` | M5 | Ajouter une note interne, avec mentions de collègues (@) |
| GET | `/api/company/applications/{applicationId}/notes/mentionable` | M5 | Collègues que l'on peut mentionner dans une note (@Prénom Nom). |
| PUT | `/api/company/applications/{applicationId}/notes/{noteId}` | M5 | Modifier ma note |
| DELETE | `/api/company/applications/{applicationId}/notes/{noteId}` | M5 | Supprimer ma note |
| GET | `/api/company/applications/{applicationId}/tests` | M8 | Tests envoyés pour une candidature et leurs résultats |
| POST | `/api/company/applications/{applicationId}/tests` | M8 | Envoie le lien unique au candidat par e-mail. |
| GET | `/api/company/applications/{applicationId}/tests/{attemptId}` | M8 | Réponses du candidat et bonnes réponses, une fois le test remis. |
| DELETE | `/api/company/applications/{applicationId}/tests/{attemptId}` | M8 | Annule un envoi pas encore commencé. |
| PUT | `/api/company/applications/{applicationId}/tests/{attemptId}/answers/{answerId}/grade` | M8 | Note d'une question ouverte ou d'un exercice de code. |
| GET | `/api/company/applications/{id}` | M5 | Fiche complète d'une candidature (profil, documents, réponses, historique) |
| GET | `/api/company/applications/{id}/documents/{documentId}/download` | M5 | `inline=true` : affichage dans l'aperçu intégré au lieu d'un téléchargement. |
| GET | `/api/company/applications/{id}/messages` | M9 | Fil de messages avec le candidat |
| POST | `/api/company/applications/{id}/messages` | M9 | Envoyer un message au candidat |
| PUT | `/api/company/applications/{id}/rating` | M5 | Noter la candidature (1 à 5 étoiles) |
| GET | `/api/company/applications/{id}/rejection-message` | M5 | Message de rejet par défaut, à afficher (et modifier) avant de rejeter. |
| POST | `/api/company/applications/{id}/reopen` | M5 | Rouvre une candidature rejetée : retour à l'étape où elle était avant le rejet (motif obligatoire). |
| GET | `/api/company/applications/{id}/sheet` | M5 | « Fiche candidat » en PDF : candidature et profil complet (utile sans CV). |
| PUT | `/api/company/applications/{id}/stage` | M5 | Changer d'étape (historisé, RG5 ; rejet avec message au candidat, RG6) |
| PUT | `/api/company/applications/{id}/tags` | M5 | Étiquettes de la candidature |
| GET | `/api/company/banner` | M3 | Bannière de l'entreprise |
| PUT | `/api/company/banner` | M3 | Déposer la bannière de l'entreprise |
| DELETE | `/api/company/banner` | M3 | Supprimer la bannière de l'entreprise |
| GET | `/api/company/departments` | M3 | Départements de l'entreprise |
| POST | `/api/company/departments` | M3 | Créer un département |
| PUT | `/api/company/departments/{id}` | M3 | Renommer un département |
| DELETE | `/api/company/departments/{id}` | M3 | Supprimer un département |
| GET | `/api/company/email-templates` | M9 | Modèles d'e-mails (personnalisés ou par défaut) et leurs variables |
| PUT | `/api/company/email-templates/{type}` | M9 | Personnaliser un modèle d'e-mail (variables vérifiées) |
| DELETE | `/api/company/email-templates/{type}` | M9 | Rétablit le texte par défaut. |
| POST | `/api/company/email-templates/{type}/preview` | M9 | Aperçu avec des valeurs d'exemple, sans enregistrer. |
| GET | `/api/company/evaluation-templates` | M8 | Grilles d'évaluation de l'entreprise |
| POST | `/api/company/evaluation-templates` | M8 | Créer une grille d'évaluation (critères pondérés) |
| GET | `/api/company/evaluation-templates/{id}` | M8 | Détail d'une grille d'évaluation |
| PUT | `/api/company/evaluation-templates/{id}` | M8 | Si la grille est déjà utilisée et que ses critères changent, une nouvelle version est créée (newVersion=true). |
| DELETE | `/api/company/evaluation-templates/{id}` | M8 | Supprime une grille jamais utilisée, archive une grille utilisée. |
| POST | `/api/company/evaluation-templates/{id}/default` | M8 | Définir la grille par défaut |
| POST | `/api/company/evaluation-templates/{id}/restore` | M8 | Réactiver une grille archivée |
| GET | `/api/company/interviews` | M7 | `memberId` absent : toute l'entreprise (ignoré pour un manager, qui ne voit que ses entretiens). |
| GET | `/api/company/interviews/members` | M7 | Membres de l'équipe dont on peut afficher l'agenda |
| GET | `/api/company/invitations` | M3 | Invitations en cours |
| POST | `/api/company/invitations` | M3 | Inviter un collaborateur par e-mail avec un rôle |
| DELETE | `/api/company/invitations/{id}` | M3 | Annuler une invitation |
| POST | `/api/company/invitations/{id}/resend` | M3 | Renvoyer une invitation |
| GET | `/api/company/jobs` | M4 | Offres de l'entreprise (recherche, statut, pagination) |
| POST | `/api/company/jobs` | M4 | Créer une offre (brouillon) ; son pipeline est copié du modèle de l'entreprise |
| GET | `/api/company/jobs/{id}` | M4 | Détail d'une offre et ses compteurs |
| PUT | `/api/company/jobs/{id}` | M4 | Modifier une offre |
| DELETE | `/api/company/jobs/{id}` | M4 | Supprimer une offre en brouillon |
| POST | `/api/company/jobs/{id}/duplicate` | M4 | Dupliquer une offre (ou créer depuis un modèle) |
| PUT | `/api/company/jobs/{id}/status` | M4 | Changer le statut d'une offre (publication réservée aux entreprises validées, RG4) |
| GET | `/api/company/jobs/{jobId}/applications` | M5 | Candidatures d'une offre (recherche, filtres, tri, pagination ; RG3) |
| POST | `/api/company/jobs/{jobId}/applications` | M5 | Ajout manuel d'un candidat (cooptation, candidature papier…). Partie « data » : JSON `ManualApplicationRequest` ; partie « cv » : fichier PDF ou DOCX facultatif. |
| POST | `/api/company/jobs/{jobId}/applications/bulk-message` | M9 | Même message à plusieurs candidatures de l'offre (variables remplacées pour chacun). |
| POST | `/api/company/jobs/{jobId}/applications/bulk-message/preview` | M9 | Aperçu d'un message groupé avant envoi |
| POST | `/api/company/jobs/{jobId}/applications/bulk-move` | M5 | Déplace (ou rejette) plusieurs candidatures d'une offre en une fois. |
| GET | `/api/company/jobs/{jobId}/applications/compare` | M5 | `ids` : identifiants des candidatures, ex. `?ids=12,15,19`. |
| GET | `/api/company/jobs/{jobId}/applications/export` | M5 | Export CSV ou Excel, avec les mêmes filtres que la liste. |
| GET | `/api/company/jobs/{jobId}/board` | M5 | Vue Kanban : candidatures par étape |
| GET | `/api/company/jobs/{jobId}/pipeline` | M6 | Étapes du pipeline de l'offre |
| PUT | `/api/company/jobs/{jobId}/pipeline` | M6 | Modifier les étapes du pipeline de l'offre |
| GET | `/api/company/jobs/{jobId}/questions` | M4 | Questions de présélection de l'offre |
| PUT | `/api/company/jobs/{jobId}/questions` | M4 | Remplacer les questions de présélection (éliminatoires ou non) |
| GET | `/api/company/jobs/{jobId}/rejection-message` | M5 | Modèle du message de rejet groupé (avec les variables {prénom}, {nom}). |
| GET | `/api/company/logo` | M3 | Logo de l'entreprise |
| PUT | `/api/company/logo` | M3 | Déposer le logo de l'entreprise |
| DELETE | `/api/company/logo` | M3 | Supprimer le logo de l'entreprise |
| GET | `/api/company/members` | M3 | Membres de l'équipe |
| DELETE | `/api/company/members/{userId}` | M3 | Désactiver un membre de l'équipe |
| PUT | `/api/company/members/{userId}/role` | M3 | Changer le rôle d'un membre |
| GET | `/api/company/pipeline` | M6 | Pipeline modèle de l'entreprise |
| PUT | `/api/company/pipeline` | M6 | Modifier le pipeline modèle (créer, renommer, réordonner, supprimer des étapes) |
| GET | `/api/company/profile` | M3 | Profil de l'entreprise |
| PUT | `/api/company/profile` | M3 | Modifier le profil de l'entreprise |
| GET | `/api/company/stats` | M11 | `from`/`to` au format AAAA-MM-JJ (par défaut : les 90 derniers jours) ; `jobId` facultatif. |
| GET | `/api/company/stats/export` | M11 | Rapport téléchargeable (Excel ou PDF), avec les mêmes filtres que le tableau de bord. |
| GET | `/api/company/talent-lists` | M10 | Listes du vivier |
| POST | `/api/company/talent-lists` | M10 | Créer une liste dans le vivier |
| DELETE | `/api/company/talent-lists/{listId}` | M10 | Supprimer une liste |
| PUT | `/api/company/talent-lists/{listId}/members/{entryId}` | M10 | Ajouter un profil à une liste |
| DELETE | `/api/company/talent-lists/{listId}/members/{entryId}` | M10 | Retirer un profil d'une liste |
| GET | `/api/company/talent-pool` | M10 | Rechercher dans le vivier (compétences, étiquettes, liste) |
| POST | `/api/company/talent-pool` | M10 | Ajout depuis une candidature ; renvoie `created=false` si le candidat y était déjà (note et étiquettes complétées). |
| GET | `/api/company/talent-pool/tags` | M10 | Étiquettes utilisées dans le vivier |
| PUT | `/api/company/talent-pool/{entryId}` | M10 | Modifier la note et les étiquettes d'un profil du vivier |
| DELETE | `/api/company/talent-pool/{entryId}` | M10 | Retirer un profil du vivier |
| POST | `/api/company/talent-pool/{entryId}/propose` | M10 | Rattache le candidat à une offre ; renvoie l'identifiant de la candidature créée. |
| GET | `/api/company/test-questions` | M8 | Banque de questions (recherche, catégorie, type) |
| POST | `/api/company/test-questions` | M8 | Créer une question (QCM, texte, code) |
| GET | `/api/company/test-questions/categories` | M8 | Catégories de questions utilisées |
| GET | `/api/company/test-questions/{id}` | M8 | Détail d'une question |
| PUT | `/api/company/test-questions/{id}` | M8 | Refusé si la question fait partie d'un test déjà envoyé (la dupliquer). |
| DELETE | `/api/company/test-questions/{id}` | M8 | Supprime une question présente dans aucun test, archive les autres. |
| POST | `/api/company/test-questions/{id}/duplicate` | M8 | Dupliquer une question |
| POST | `/api/company/test-questions/{id}/restore` | M8 | Réactiver une question archivée |
| GET | `/api/company/tests` | M8 | Tests en ligne de l'entreprise |
| POST | `/api/company/tests` | M8 | Créer un test (questions, durée) |
| GET | `/api/company/tests/{id}` | M8 | Détail d'un test |
| PUT | `/api/company/tests/{id}` | M8 | Refusé si le test a déjà été envoyé à un candidat (le dupliquer). |
| DELETE | `/api/company/tests/{id}` | M8 | Supprime un test jamais envoyé, archive les autres. |
| POST | `/api/company/tests/{id}/duplicate` | M8 | Dupliquer un test |
| POST | `/api/company/tests/{id}/restore` | M8 | Réactiver un test archivé |

## Administration

Rôle requis : SUPER_ADMIN.

| Verbe | Chemin | Module | Description |
|---|---|---|---|
| GET | `/api/admin/audit` | M12 | Journal d'audit, du plus récent au plus ancien ; `actor` : recherche dans l'e-mail de l'auteur. |
| GET | `/api/admin/companies` | M12 | Liste des entreprises (recherche, filtre par statut, pagination) |
| GET | `/api/admin/companies/{id}` | M12 | Fiche d'une entreprise : informations, membres, offres, historique des décisions |
| PUT | `/api/admin/companies/{id}/status` | M12 | Validation, refus (motif obligatoire), suspension (motif obligatoire) ou levée de suspension. |
| PUT | `/api/admin/jobs/{jobId}/moderation` | M12 | Classer les signalements, retirer l'offre (motif obligatoire) ou lever le retrait. |
| GET | `/api/admin/referentials/{kind}` | M12 | Valeurs d'un référentiel (secteurs, compétences, villes…) avec leur nombre d'utilisations |
| POST | `/api/admin/referentials/{kind}` | M12 | Ajouter une valeur à un référentiel |
| POST | `/api/admin/referentials/{kind}/merge` | M12 | Fusionner des doublons dans une valeur unique (données existantes mises à jour) |
| PUT | `/api/admin/referentials/{kind}/{id}` | M12 | Renommer une valeur de référentiel |
| POST | `/api/admin/referentials/{kind}/{id}/archive` | M12 | Archiver une valeur (plus proposée, données conservées) |
| POST | `/api/admin/referentials/{kind}/{id}/restore` | M12 | Réactiver une valeur archivée |
| GET | `/api/admin/reports` | M12 | Signalements regroupés par offre (`open=true` : seulement ceux à traiter). |
| GET | `/api/admin/stats` | M12 | Statistiques globales de la plateforme (M11) : 90 derniers jours par défaut, 366 jours au maximum. |
| GET | `/api/admin/users` | M12 | Liste des comptes (recherche, rôle, statut, pagination) |
| POST | `/api/admin/users/{id}/erase` | M12 | Droit à l'effacement d'un candidat, sur demande reçue hors plateforme (11.8) : définitif. |
| PUT | `/api/admin/users/{id}/status` | M12 | Suspendre, fermer ou réactiver un compte (motif facultatif, e-mail à la personne) |

## Commun

Rôle requis : tout utilisateur connecté.

| Verbe | Chemin | Module | Description |
|---|---|---|---|
| GET | `/api/me` | M1 | Utilisateur connecté (identifiant, e-mail, rôle) |
| GET | `/api/notifications` | M9 | Mes notifications (pagination, non lues seulement en option) |
| GET | `/api/notifications/preferences` | M9 | Mes préférences de notification (application, e-mail) |
| PUT | `/api/notifications/preferences` | M9 | Modifier mes préférences de notification |
| POST | `/api/notifications/read-all` | M9 | Tout marquer comme lu |
| GET | `/api/notifications/unread-count` | M9 | Compteur de la cloche, interrogé régulièrement : réponse minimale. |
| POST | `/api/notifications/{id}/read` | M9 | Marquer une notification comme lue |
| POST | `/api/session/refresh` |  | Session glissante : nouveau jeton et rôle actuel du compte, demandés par l'application tant que l'utilisateur est actif. |
