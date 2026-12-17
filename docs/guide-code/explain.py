"""Chapitre « Le code expliqué » : extraits réels lus dans les fichiers au moment de la génération, puis commentés."""
import re

import os

ROOT = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', '..')).replace('\\', '/')
B = ROOT + '/platform-backend/src/main/java/platform/'
F = ROOT + '/plateform-frontend/src/'


def java_method(path, name, occurrence=0):
    """Source exacte d'une méthode Java (annotations et Javadoc comprises), par appariement des accolades."""
    src = open(path, encoding='utf-8').read()
    starts = []
    for m in re.finditer(r'\n( {4})([^\n]*?)\b' + re.escape(name) + r'\s*\(', src):
        before = m.group(2).strip()
        # déclaration : un type (et des modificateurs) avant le nom, pas un appel
        if not before or '=' in before or '(' in before or before.split()[0] in ('if', 'return', 'else', 'throw', 'new'):
            continue
        starts.append(m.start())
    pos = starts[occurrence]
    # remonter aux annotations et à la Javadoc
    begin = pos
    lines = src[:pos].split('\n')
    k = len(lines) - 1
    while k > 0 and (lines[k].strip().startswith('@') or lines[k].strip().startswith('*') or lines[k].strip().startswith('/**')
                     or lines[k].strip().startswith('//')):
        k -= 1
    begin = len('\n'.join(lines[:k + 1]))
    brace = src.find('{', pos)
    semi = src.find(';', pos)
    if semi != -1 and semi < brace:
        return src[begin:semi + 1].strip('\n')
    depth, i = 0, brace
    while True:
        if src[i] == '{':
            depth += 1
        elif src[i] == '}':
            depth -= 1
            if depth == 0:
                break
        i += 1
    return src[begin:i + 1].strip('\n')


def lines(path, start_pat, end_pat=None, count=None):
    src = open(path, encoding='utf-8').read().split('\n')
    i = next(n for n, l in enumerate(src) if re.search(start_pat, l))
    if count:
        return '\n'.join(src[i:i + count])
    j = next(n for n in range(i + 1, len(src)) if re.search(end_pat, src[n]))
    return '\n'.join(src[i:j + 1])


def whole(path):
    return open(path, encoding='utf-8').read().strip()


def dedent(code):
    ls = code.split('\n')
    ind = min((len(l) - len(l.lstrip()) for l in ls if l.strip()), default=0)
    return '\n'.join(l[ind:] for l in ls)


def chapters():
    """[(titre, introduction, code, langage, [points expliqués])]."""
    C = []

    C.append(('1. Le démarrage du backend', "Tout commence par une classe minuscule. L'annotation @SpringBootApplication "
              "demande à Spring de parcourir le paquet platform, de créer chaque composant (@RestController, @Service, "
              "@Repository, @Component, @Configuration) et de les relier entre eux.",
              dedent(lines(B + 'PlatformBackend.java', r'@SpringBootApplication', r'^}')), 'java',
              ["SpringApplication.run démarre le serveur web intégré (Tomcat) sur le port configuré (8087 par défaut).",
               "Avant d'accepter les requêtes, Flyway applique les migrations SQL manquantes, puis Hibernate vérifie que "
               "les entités correspondent exactement aux tables (ddl-auto=validate) : sinon l'application refuse de démarrer.",
               "Les composants ne se créent pas à la main : Spring les injecte par constructeur. C'est pourquoi les "
               "services déclarent leurs dépendances en champs private final, et Lombok (@RequiredArgsConstructor) "
               "écrit le constructeur."]))

    C.append(('2. Chaque requête passe par le filtre JWT', "Après la connexion, le navigateur envoie le jeton dans "
              "l'en-tête Authorization de chaque requête. Ce filtre, exécuté avant tout contrôleur, transforme ce "
              "jeton en utilisateur connecté.",
              dedent(java_method(B + 'security/JwtAuthFilter.java', 'doFilterInternal')), 'java',
              ["On ne lit l'en-tête que s'il commence par « Bearer » et si personne n'est encore authentifié pour cette requête.",
               "isTokenValid vérifie la signature (secret du serveur) et la date d'expiration : un jeton modifié ou périmé est ignoré.",
               "L'utilisateur est rechargé depuis la base à chaque requête : un compte suspendu ou une entreprise suspendue "
               "(isEnabled) perd l'accès immédiatement, même si son jeton est encore valide.",
               "Si le jeton est absent ou invalide, la requête continue sans utilisateur : la configuration de sécurité "
               "renverra alors 401 sur une route protégée.",
               "Le jeton lui-même est fabriqué par JwtService.generateToken (extrait suivant)."]))

    C.append(('3. La fabrication du jeton', "Le jeton JWT contient l'e-mail, l'identifiant et le rôle, signés avec le "
              "secret du serveur. Personne ne peut le falsifier sans ce secret.",
              dedent(java_method(B + 'security/JwtService.java', 'generateToken')), 'java',
              ["setSubject : l'e-mail, relu par le filtre pour retrouver l'utilisateur.",
               "setExpiration : durée de validité (JWT_ACCESS_EXPIRATION_MINUTES).",
               "signWith(key, HS256) : signature HMAC-SHA256 ; le constructeur de JwtService refuse un secret de moins "
               "de 32 octets (vérifié par JwtServiceTest)."]))

    C.append(('4. Les routes ouvertes et protégées', "La configuration de sécurité déclare, une fois pour toutes, qui a "
              "le droit d'appeler quelle famille de routes.",
              dedent(lines(B + 'configs/SecurityConfig.java', r'\.csrf\(', r'addFilterBefore\(jwtAuthFilter')), 'java',
              ["csrf désactivé et sessions STATELESS : l'API n'utilise pas de cookie de session, seulement le jeton "
               "(la protection CSRF n'a donc pas lieu d'être).",
               "requestMatchers associe chaque préfixe à un rôle : /api/admin/** au super administrateur, "
               "/api/candidate/** aux candidats, /api/company/** aux membres d'entreprise ; quelques routes publiques "
               "sont ouvertes (permitAll).",
               "addFilterBefore place le filtre JWT (extrait 2) avant le filtre standard de Spring ; le filtre de "
               "limite de débit est déclaré à part (AuthRateLimitFilter).",
               "Ces règles sont un premier niveau : chaque service vérifie ensuite les droits fins (rôle dans "
               "l'entreprise, offre assignée au manager…)."]))

    C.append(('5. Du contrôleur au service', "Exemple complet : déplacer une candidature dans le pipeline. Le "
              "contrôleur ne fait que recevoir, valider et déléguer.",
              dedent(java_method(B + 'controllers/RecruiterApplicationController.java', 'move')), 'java',
              ["@PutMapping associe la méthode à PUT /api/company/applications/{id}/stage.",
               "@AuthenticationPrincipal fournit l'utilisateur authentifié par le filtre JWT ; Actor.of en tire "
               "l'identité utile aux services (utilisateur, entreprise, rôle).",
               "@Valid déclenche la validation du corps de la requête (MoveStageRequest) : en cas d'erreur, la réponse "
               "400 détaille chaque champ, sans entrer dans la méthode.",
               "Toute la logique est dans ApplicationStageService.move (extrait suivant)."]))

    C.append(('6. Une règle de gestion dans un service', "Le service applique les règles : droits, conflit de "
              "modification, motif obligatoire, historique (RG5), message au candidat (RG6).",
              dedent(java_method(B + 'services/ApplicationStageService.java', 'move')), 'java',
              ["ensureCanManage : un manager peut consulter et évaluer, mais pas déplacer les candidatures.",
               "findApplication (extrait 7) garantit que la candidature appartient à l'entreprise de l'appelant (RG3).",
               "expectedStageId : si un collègue a déplacé la candidature entre-temps, on refuse (409) au lieu "
               "d'écraser son action.",
               "requireReason / whyNotMovable : motif exigé pour certaines étapes, candidature retirée non déplaçable "
               "(erreur 422 avec un message clair).",
               "apply enregistre le changement et une ligne d'historique (auteur, date, motif : RG5), puis prépare le "
               "message au candidat si on le rejette (RG6). L'e-mail ne part qu'une fois la transaction validée."]))

    C.append(('7. L\'isolation entre entreprises (RG3)', "Une seule méthode sert d'entrée à toutes les actions sur une "
              "candidature : elle ne cherche que parmi les candidatures de l'entreprise de l'appelant.",
              dedent(lines(B + 'services/RecruiterApplicationService.java', r'Application findApplication\(', r'^    }')), 'java',
              ["findByIdAndJobCompanyId : Spring Data écrit la requête « candidature dont l'id vaut X et dont l'offre "
               "appartient à l'entreprise Y ». Une candidature d'une autre entreprise n'est donc jamais chargée.",
               "Résultat : 404 « introuvable », et non 403 : on ne révèle même pas qu'elle existe.",
               "ensureAssigned limite un manager aux offres qui lui sont assignées.",
               "Le test test_10_securite_isolation tente l'accès de l'entreprise B à toutes les données de A, sur "
               "toutes les routes : chaque tentative est refusée."]))

    C.append(('8. Le masquage des évaluations (RG10)', "Un évaluateur ne voit les notes de ses collègues qu'après avoir "
              "soumis la sienne, pour éviter d'être influencé.",
              dedent(java_method(B + 'services/EvaluationService.java', 'othersVisible')), 'java',
              ["Si j'ai déjà soumis une évaluation : je vois celles des autres.",
               "Si j'ai un brouillon en cours : je ne vois rien.",
               "Si je n'ai rien commencé : je vois tout, sauf si je suis désigné évaluateur de l'offre, manager de "
               "l'offre, ou de rôle manager (je dois d'abord donner mon avis).",
               "La même méthode sert à la liste des évaluations, au score global, à la comparaison de candidats et "
               "aux comptes rendus d'entretien. Elle est testée par EvaluationRulesTest (11 cas) et test_13."]))

    C.append(('9. Une requête JPQL : les conflits d\'agenda (RG9)', "Pour refuser deux entretiens au même moment pour "
              "le même recruteur, on cherche les entretiens actifs qui chevauchent le créneau demandé.",
              dedent(lines(ROOT + '/platform-backend/src/main/java/platform/repositories/InterviewRepository.java',
                           r'select distinct i from Interview i', r'Long excludeId\);')), 'java',
              ["Deux créneaux se chevauchent si le premier commence avant la fin du second et finit après son début "
               "(i.startsAt < :end and i.endsAt > :start).",
               "join i.participants p … p.id in :userIds : seuls les entretiens des mêmes participants comptent.",
               "i.status in :statuses : un entretien annulé ou réalisé ne bloque plus le créneau.",
               "excludeId : lors d'un report, l'entretien ne doit pas entrer en conflit avec lui-même.",
               "Le projet n'utilise que du JPQL (langage de requêtes sur les entités) : indépendant du nom du schéma "
               "et protégé contre les injections SQL grâce aux paramètres :nom."]))

    C.append(('10. Les erreurs transformées en réponses claires', "Les services lèvent des exceptions métier ; un "
              "gestionnaire central les transforme en réponses JSON avec le bon code HTTP.",
              dedent(lines(B + 'exception/GlobalExceptionHandler.java', r'@ExceptionHandler\(ResourceNotFoundException', r'return build\(HttpStatus.UNPROCESSABLE_ENTITY')) + '\n    }', 'java',
              ["@RestControllerAdvice (sur la classe) applique ce gestionnaire à tous les contrôleurs.",
               "ResourceNotFoundException → 404, ConflictException → 409, BusinessException → 422 ; la modification "
               "simultanée d'un même objet (@Version) devient aussi un 409.",
               "Le message est celui écrit dans le service, en français, et s'affiche tel quel dans l'interface.",
               "Une erreur imprévue donne un 500 générique, sans détail technique (journalisée côté serveur)."]))

    C.append(('11. Le contrôle des fichiers déposés', "On ne fait pas confiance à l'extension d'un fichier : on lit "
              "ses premiers octets (sa « signature »).",
              dedent(java_method(B + 'storage/FileValidator.java', 'detect')) + '\n\n' +
              dedent(java_method(B + 'storage/FileValidator.java', 'startsWith')), 'java',
              ["Un PDF commence toujours par « %PDF- », un DOCX est une archive ZIP (« PK »), un JPEG par FF D8 FF, un PNG "
               "par sa signature de 8 octets.",
               "Un fichier renommé (ex. un exécutable appelé cv.pdf) est donc refusé.",
               "Le fichier est ensuite enregistré sous un nom aléatoire (FileStorageService) et ne peut être "
               "téléchargé que par l'API, après vérification des droits."]))

    C.append(('12. Une migration : le journal d\'audit protégé', "Les tables sont créées par des scripts SQL "
              "versionnés. Celui-ci ajoute un déclencheur qui rend le journal d'audit non modifiable.",
              whole(ROOT + '/platform-backend/src/main/resources/db/migration/V25__account_erasure.sql'), 'sql',
              ["Flyway exécute chaque fichier V<numéro> une seule fois, dans l'ordre, et le note dans la table "
               "flyway_schema_history.",
               "Le déclencheur s'exécute avant toute modification ou suppression d'une ligne du journal : il lève une "
               "erreur, quelle que soit l'origine (application ou SQL direct).",
               "Seule exception : remplacer l'e-mail de l'auteur par le pseudonyme fixe d'un compte effacé (droit à "
               "l'effacement), sans toucher aux autres colonnes. La suppression n'est permise qu'au-delà de 12 mois."]))

    C.append(('13. Côté frontend : un service et l\'état partagé', "Le service d'authentification garde l'utilisateur "
              "connecté dans un signal, lu par toute l'application (menu, gardes, pages).",
              dedent(lines(F + 'core/services/auth.service.ts', r'export class AuthService', r'^  logout\(\)', None) + '\n    …'), 'ts',
              ["signal<AuthUser | null> : une valeur observable ; quand elle change, Angular met à jour les seuls "
               "éléments qui la lisent.",
               "asReadonly : les composants lisent user(), mais seul le service peut le modifier.",
               "computed : isLoggedIn se recalcule automatiquement à partir de user.",
               "login : l'appel HTTP renvoie un Observable ; tap enregistre le jeton et l'utilisateur dans le "
               "stockage du navigateur puis met à jour le signal."]))

    C.append(('14. Côté frontend : l\'intercepteur HTTP', "Chaque appel HTTP de l'application passe par cette "
              "fonction avant de partir et à son retour.",
              whole(F + 'core/interceptors/auth.interceptor.ts'), 'ts',
              ["Le jeton n'est ajouté qu'aux appels de notre API, jamais aux routes d'authentification ni à un autre site.",
               "req.clone : les requêtes Angular sont immuables, on en crée une copie avec l'en-tête Authorization.",
               "Sur une réponse 401 (jeton expiré), la session est fermée et l'utilisateur renvoyé vers la connexion, "
               "sauf si la requête était partie avant une déconnexion (cas de la suppression du compte)."]))

    C.append(('15. Côté frontend : les gardes de route', "Une garde décide, avant d'afficher une page, si l'utilisateur "
              "y a droit.",
              whole(F + 'core/guards/auth.guards.ts'), 'ts',
              ["authGuard : page réservée aux utilisateurs connectés ; sinon redirection vers /login en gardant "
               "l'adresse demandée (returnUrl) pour y revenir après connexion.",
               "roleGuard(['CANDIDAT']) : fabrique une garde pour une liste de rôles ; un utilisateur connecté avec un "
               "autre rôle est renvoyé vers son propre espace.",
               "guestGuard : un utilisateur déjà connecté ne revoit pas les pages de connexion ou d'inscription.",
               "Ces gardes améliorent l'expérience ; la vraie protection reste côté serveur (extraits 4 et 7)."]))

    C.append(('16. Côté frontend : un composant avec signaux', "La barre de navigation montre l'écriture moderne "
              "d'un composant Angular : autonome, OnPush, état en signaux.",
              dedent(lines(F + 'app/layout/navbar/navbar.ts', r'@Component\(\{', r'^}$')), 'ts',
              ["@Component sans NgModule : le composant déclare lui-même ce qu'il utilise (imports).",
               "ChangeDetectionStrategy.OnPush : Angular ne recalcule l'affichage que lorsqu'un signal lu change.",
               "host: { '(keydown.escape)' … } : la touche Échap ferme le menu, puis le focus revient sur le bouton "
               "(accessibilité au clavier).",
               "inject() remplace l'injection par constructeur ; takeUntilDestroyed arrête l'abonnement aux "
               "événements du routeur quand le composant disparaît (pas de fuite mémoire).",
               "Le menu se replie automatiquement à chaque changement de page (NavigationEnd)."]))
    return C
