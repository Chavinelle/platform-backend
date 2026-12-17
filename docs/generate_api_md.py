"""Génère docs/API.md à partir des contrôleurs Java (chemins, verbes et commentaires Javadoc).

    python docs/generate_api_md.py

À relancer après l'ajout ou la modification d'un endpoint : la documentation suit ainsi toujours le code.
La description complète (corps des requêtes, réponses) est dans Swagger UI : /app/swagger-ui.html.
"""
import glob
import os
import re

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CONTROLLERS = os.path.join(ROOT, 'src', 'main', 'java', 'platform', 'controllers')
OUT = os.path.join(ROOT, 'docs', 'API.md')

MODULES = {
    'AuthController': 'M1', 'UserController': 'M1', 'CandidateAccountController': 'M1, M13',
    'InvitationPublicController': 'M3',
    'CandidateProfileController': 'M2', 'ProfileSectionController': 'M2', 'DocumentController': 'M2',
    'SavedJobController': 'M2', 'CandidateApplicationController': 'M2', 'MyApplicationController': 'M2',
    'PublicJobController': 'M2', 'CandidateDashboardController': 'M11',
    'PublicCompanyController': 'M3', 'CompanyProfileController': 'M3', 'CompanyTeamController': 'M3',
    'DepartmentController': 'M3',
    'JobController': 'M4', 'JobQuestionController': 'M4', 'PipelineController': 'M6',
    'RecruiterApplicationController': 'M5', 'ApplicationNoteController': 'M5', 'ApplicationComparisonController': 'M5',
    'InterviewController': 'M7', 'InterviewCalendarController': 'M7',
    'EvaluationController': 'M8', 'EvaluationTemplateController': 'M8', 'TestQuestionController': 'M8',
    'OnlineTestController': 'M8', 'TestAttemptController': 'M8', 'PublicTestController': 'M8',
    'ApplicationMessageController': 'M9', 'EmailTemplateController': 'M9', 'NotificationController': 'M9',
    'TalentPoolController': 'M10', 'RecruitmentStatsController': 'M11',
    'AdminController': 'M12', 'ReferentialController': 'M12', 'PublicJobReportController': 'M12',
}

SECTIONS = [
    ('/api/auth/', 'Authentification et invitations', 'aucun (public)'),
    ('/api/public/', 'Public', 'aucun (public)'),
    ('/api/candidate/', 'Espace candidat', 'CANDIDAT'),
    ('/api/company/', 'Espace entreprise', 'ADMIN_ENTREPRISE, RECRUTEUR, MANAGER (selon l\'action)'),
    ('/api/admin/', 'Administration', 'SUPER_ADMIN'),
    ('/api/', 'Commun', 'tout utilisateur connecté'),
]

MAPPING = re.compile(r'@(Get|Post|Put|Delete|Patch)Mapping(?:\(\s*(?:value\s*=\s*)?"([^"]*)"[^)]*\)|\([^)]*\))?')


def javadoc_before(src, pos):
    """Premier paragraphe du commentaire /** */ placé juste avant l'annotation (seules d'autres annotations entre les deux)."""
    end = src.rfind('*/', 0, pos)
    if end < 0:
        return ''
    between = src[end + 2:pos]
    if re.sub(r'@\w+(\([^)]*\))?|\s', '', between):
        return ''                                     # autre code entre le commentaire et la méthode
    start = src.rfind('/**', 0, end)
    text = src[start + 3:end]
    text = re.sub(r'^\s*\*\s?', '', text, flags=re.M).strip()
    text = re.sub(r'\{@(?:code|link)\s+([^}]*)\}', r'`\1`', text)
    text = re.sub(r'<[^>]+>', '', text)
    first = re.split(r'\n\s*\n', text)[0]
    return ' '.join(first.split()).replace('|', '\\|')


def endpoints():
    rows = []
    for f in sorted(glob.glob(os.path.join(CONTROLLERS, '*.java'))):
        src = open(f, encoding='utf-8').read()
        # lignes commentées (« // ») neutralisées sans décaler les positions
        src = re.sub(r'(?m)^[ 	]*//.*$', lambda m: ' ' * len(m.group(0)), src)
        name = os.path.basename(f)[:-5]
        m = re.search(r'@RequestMapping\("([^"]+)"\)', src)
        base = m.group(1) if m else ''
        for mm in MAPPING.finditer(src):
            path = base + (mm.group(2) or '')
            rows.append((path, mm.group(1).upper(), name, javadoc_before(src, mm.start())))
    return rows


def extra_descriptions():
    """Descriptions écrites à la main pour les méthodes sans Javadoc (docs/api-descriptions.tsv)."""
    path = os.path.join(ROOT, 'docs', 'api-descriptions.tsv')
    result = {}
    for line in open(path, encoding='utf-8'):
        if line.strip() and not line.startswith('#'):
            verb, route, text = line.rstrip('\n').split('\t', 2)
            result[(verb, route)] = text.replace('|', '\\|')
    return result


def main():
    extra = extra_descriptions()
    rows = [(p, v, c, d or extra.get((v, p), '')) for p, v, c, d in endpoints()]
    missing = [f'{v} {p}' for p, v, c, d in rows if not d]
    if missing:
        print('Sans description :', *missing, sep='\n  ')
    out = ['# API REST : liste des endpoints', '',
           '> Fichier généré par `python docs/generate_api_md.py` à partir des contrôleurs : ne pas modifier à la main.',
           '> Détail des corps de requête et des réponses : **Swagger UI** sur `/app/swagger-ui.html`',
           '> (désactivé en production sauf `API_DOCS_ENABLED=true`).', '',
           f'**{len(rows)} endpoints**, tous préfixés par `/app` (contexte du serveur). Authentification : en-tête',
           '`Authorization: Bearer <jeton>` obtenu par `POST /api/auth/login`, sauf pour les routes publiques.', '',
           '| Code | Signification |', '|---|---|',
           '| 400 | Données invalides (détail par champ dans `fieldErrors`) |',
           '| 401 | Non connecté, jeton absent, expiré ou invalide |',
           '| 403 | Action interdite pour ce rôle |',
           '| 404 | Introuvable, ou appartenant à une autre entreprise (on ne révèle pas son existence) |',
           '| 409 | Conflit : doublon, ou modification faite entre-temps dans un autre onglet |',
           '| 422 | Règle métier non respectée (ex. offre clôturée, RG2) |',
           '| 429 | Trop de tentatives sur les routes d\'authentification (20 par minute) |', '']
    done = set()
    for prefix, title, role in SECTIONS:
        section = [r for r in rows if r[0].startswith(prefix) and r not in done]
        if not section:
            continue
        done.update(section)
        out += [f'## {title}', '', f'Rôle requis : {role}.', '',
                '| Verbe | Chemin | Module | Description |', '|---|---|---|---|']
        for path, verb, ctrl, doc in sorted(section, key=lambda r: (r[0], ['GET', 'POST', 'PUT', 'PATCH', 'DELETE'].index(r[1]))):
            out.append(f'| {verb} | `{path}` | {MODULES.get(ctrl, "")} | {doc} |')
        out.append('')
    open(OUT, 'w', encoding='utf-8', newline='\n').write('\n'.join(out))
    print(f'{OUT} : {len(rows)} endpoints')


if __name__ == '__main__':
    main()
