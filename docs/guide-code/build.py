"""Construit « Guide du code source » (PDF) : chapitres expliqués + fiche de chaque fichier."""
import json
import os
import re
import sys
from collections import defaultdict
from xml.sax.saxutils import escape

from reportlab.lib import colors
from reportlab.lib.enums import TA_CENTER
from reportlab.lib.pagesizes import A4
from reportlab.lib.styles import ParagraphStyle
from reportlab.lib.units import mm
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.platypus import (BaseDocTemplate, Frame, PageTemplate, Paragraph, Spacer, PageBreak, Table, TableStyle,
                                KeepTogether, CondPageBreak, Preformatted)
from reportlab.platypus.tableofcontents import TableOfContents

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from descriptions import D  # noqa: E402
import explain  # noqa: E402

ROOT = os.path.abspath(os.path.join(HERE, '..', '..', '..')).replace('\\', '/')
# par défaut : platform-backend/docs/Guide_du_code.pdf
OUT = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(HERE), 'Guide_du_code.pdf')

# ------------------------------------------------------------------ polices et styles
# polices Windows (Segoe UI, Consolas) ; ailleurs, indiquer le dossier qui les contient dans GUIDE_FONTS
FONTS = os.environ.get('GUIDE_FONTS', 'C:/Windows/Fonts/').rstrip('/\\') + '/'
pdfmetrics.registerFont(TTFont('Body', FONTS + 'segoeui.ttf'))
pdfmetrics.registerFont(TTFont('Body-Bold', FONTS + 'segoeuib.ttf'))
pdfmetrics.registerFont(TTFont('Body-Italic', FONTS + 'segoeuii.ttf'))
pdfmetrics.registerFont(TTFont('Code', FONTS + 'consola.ttf'))
pdfmetrics.registerFont(TTFont('Code-Bold', FONTS + 'consolab.ttf'))
from reportlab.pdfbase.pdfmetrics import registerFontFamily  # noqa: E402
registerFontFamily('Body', normal='Body', bold='Body-Bold', italic='Body-Italic', boldItalic='Body-Bold')
registerFontFamily('Code', normal='Code', bold='Code-Bold', italic='Code', boldItalic='Code-Bold')

INK = colors.HexColor('#1f2937')
MUTED = colors.HexColor('#5b6472')
ACCENT = colors.HexColor('#1d4ed8')
RULE = colors.HexColor('#d7dce3')
CODE_BG = colors.HexColor('#f5f7fa')

S = {
    'title': ParagraphStyle('title', fontName='Body-Bold', fontSize=26, leading=32, textColor=INK, alignment=TA_CENTER),
    'subtitle': ParagraphStyle('subtitle', fontName='Body', fontSize=13, leading=18, textColor=MUTED, alignment=TA_CENTER),
    'h1': ParagraphStyle('h1', fontName='Body-Bold', fontSize=20, leading=25, textColor=INK, spaceAfter=8),
    'h2': ParagraphStyle('h2', fontName='Body-Bold', fontSize=14, leading=18, textColor=ACCENT, spaceBefore=10, spaceAfter=4),
    'h3': ParagraphStyle('h3', fontName='Body-Bold', fontSize=10.5, leading=13, textColor=INK, spaceBefore=7, spaceAfter=1),
    'path': ParagraphStyle('path', fontName='Code', fontSize=7, leading=9, textColor=MUTED, spaceAfter=2),
    'body': ParagraphStyle('body', fontName='Body', fontSize=9, leading=12.2, textColor=INK, spaceAfter=3),
    'small': ParagraphStyle('small', fontName='Body', fontSize=8, leading=10.5, textColor=INK, spaceAfter=1.5),
    'muted': ParagraphStyle('muted', fontName='Body', fontSize=8, leading=10.5, textColor=MUTED, spaceAfter=2),
    'point': ParagraphStyle('point', fontName='Body', fontSize=9, leading=12.2, textColor=INK, leftIndent=12,
                            bulletIndent=2, spaceAfter=2),
    'cell': ParagraphStyle('cell', fontName='Body', fontSize=7.6, leading=9.6, textColor=INK),
    'cellcode': ParagraphStyle('cellcode', fontName='Code', fontSize=7.2, leading=9.2, textColor=INK),
    'sig': ParagraphStyle('sig', fontName='Code', fontSize=7.4, leading=9.4, textColor=colors.HexColor('#0b3d91'),
                          leftIndent=8, spaceBefore=2),
    'sigdoc': ParagraphStyle('sigdoc', fontName='Body', fontSize=8, leading=10.4, textColor=INK, leftIndent=18, spaceAfter=1),
    'code': ParagraphStyle('code', fontName='Code', fontSize=7.4, leading=9.2, textColor=INK),
    'toc0': ParagraphStyle('toc0', fontName='Body-Bold', fontSize=10.5, leading=15, leftIndent=0),
    'toc1': ParagraphStyle('toc1', fontName='Body', fontSize=9, leading=12, leftIndent=14),
}


def P(text, style='body'):
    return Paragraph(text, S[style])


def esc(t):
    return escape(t or '')


def code_inline(t):
    return f'<font face="Code" size="7.6">{esc(t)}</font>'


# ------------------------------------------------------------------ document et table des matières
class Doc(BaseDocTemplate):
    def __init__(self, path):
        super().__init__(path, pagesize=A4, leftMargin=18 * mm, rightMargin=18 * mm, topMargin=18 * mm,
                         bottomMargin=16 * mm, title='Guide du code source', author='Plateforme de recrutement',
                         subject='Explication des fichiers du backend et du frontend')
        frame = Frame(self.leftMargin, self.bottomMargin, self.width, self.height, id='f')
        self.addPageTemplates([PageTemplate('cover', [frame], onPage=lambda c, d: None),
                               PageTemplate('page', [frame], onPage=self.decorate)])

    def decorate(self, c, d):
        c.saveState()
        c.setFont('Body', 7.5)
        c.setFillColor(MUTED)
        c.drawString(self.leftMargin, A4[1] - 11 * mm, 'Plateforme de recrutement · Guide du code source')
        c.drawRightString(A4[0] - self.rightMargin, 9 * mm, str(c.getPageNumber()))
        c.setStrokeColor(RULE)
        c.line(self.leftMargin, A4[1] - 12.5 * mm, A4[0] - self.rightMargin, A4[1] - 12.5 * mm)
        c.restoreState()

    def afterFlowable(self, f):
        if isinstance(f, Paragraph) and getattr(f, 'toc_level', None) is not None:
            key = 'k%d' % id(f)
            self.canv.bookmarkPage(key)
            self.notify('TOCEntry', (f.toc_level, f.getPlainText(), self.page, key))
            self.canv.addOutlineEntry(f.getPlainText(), key, level=f.toc_level, closed=f.toc_level > 0)


def heading(text, level):
    p = Paragraph(text, S['h1' if level == 0 else 'h2'])
    p.toc_level = level
    return p


def code_block(code, max_chars=112):
    out = []
    for line in code.replace('\t', '    ').split('\n'):
        while len(line) > max_chars:
            cut = line.rfind(' ', 0, max_chars)
            cut = cut if cut > 40 else max_chars
            out.append(line[:cut])
            line = '        ' + line[cut:].lstrip()
        out.append(line)
    pre = Preformatted('\n'.join(out), S['code'])
    t = Table([[pre]], colWidths=[174 * mm])
    t.setStyle(TableStyle([('BACKGROUND', (0, 0), (-1, -1), CODE_BG), ('BOX', (0, 0), (-1, -1), 0.4, RULE),
                           ('LEFTPADDING', (0, 0), (-1, -1), 6), ('RIGHTPADDING', (0, 0), (-1, -1), 4),
                           ('TOPPADDING', (0, 0), (-1, -1), 4), ('BOTTOMPADDING', (0, 0), (-1, -1), 4)]))
    return t


def table(rows, widths, header=True):
    data = [[Paragraph(c if isinstance(c, str) else str(c), S['cell'] if j or not header else S['cell'])
             for j, c in enumerate(r)] for r in rows]
    t = Table(data, colWidths=[w * mm for w in widths], repeatRows=1 if header else 0)
    st = [('GRID', (0, 0), (-1, -1), 0.3, RULE), ('VALIGN', (0, 0), (-1, -1), 'TOP'),
          ('LEFTPADDING', (0, 0), (-1, -1), 3), ('RIGHTPADDING', (0, 0), (-1, -1), 3),
          ('TOPPADDING', (0, 0), (-1, -1), 1.5), ('BOTTOMPADDING', (0, 0), (-1, -1), 1.5)]
    if header:
        st += [('BACKGROUND', (0, 0), (-1, 0), colors.HexColor('#eef2f7'))]
    t.setStyle(TableStyle(st))
    return t


# ------------------------------------------------------------------ aides de description
VERBS = [('ngOnInit', "Au chargement du composant"), ('ngOnDestroy', "À la destruction du composant"),
         ('constructor', "Constructeur : abonnements et effets mis en place à la création"),
         ('get', 'Renvoie'), ('list', 'Liste'), ('find', 'Recherche'), ('search', 'Recherche'), ('create', 'Crée'),
         ('add', 'Ajoute'), ('update', 'Met à jour'), ('save', 'Enregistre'), ('delete', 'Supprime'),
         ('remove', 'Retire'), ('to', 'Convertit en objet de réponse'), ('is', 'Indique si'), ('has', 'Indique si'),
         ('can', 'Indique si l\'on peut'), ('ensure', 'Vérifie, sinon lève une erreur'), ('require', 'Exige'),
         ('validate', 'Valide'), ('check', 'Contrôle'), ('send', 'Envoie'), ('notify', 'Notifie'), ('build', 'Construit'),
         ('apply', 'Applique les données reçues'), ('copy', 'Copie'), ('clean', 'Nettoie une saisie'), ('count', 'Compte'),
         ('compute', 'Calcule'), ('load', 'Charge'), ('parse', 'Analyse'), ('format', 'Met en forme'),
         ('handle', 'Traite l\'erreur'), ('run', 'Exécute la tâche'), ('record', 'Enregistre'), ('reset', 'Réinitialise'),
         ('mark', 'Marque'), ('set', 'Définit'), ('change', 'Change'), ('move', 'Déplace'), ('accept', 'Accepte'),
         ('cancel', 'Annule'), ('resend', 'Renvoie à nouveau'), ('invite', 'Invite'), ('upload', 'Dépose'),
         ('download', 'Télécharge'), ('export', 'Exporte'), ('submit', 'Soumet'), ('start', 'Démarre'),
         ('open', 'Ouvre'), ('close', 'Ferme'), ('toggle', 'Bascule'), ('on', 'Réagit à'), ('select', 'Sélectionne'),
         ('rate', 'Note'), ('reload', 'Recharge'), ('refresh', 'Actualise'), ('go', 'Va à'), ('confirm', 'Confirme'),
         ('ask', 'Demande confirmation pour'), ('respond', 'Répond à'), ('reply', 'Répond à'), ('withdraw', 'Retire'),
         ('publish', 'Publie'), ('duplicate', 'Duplique'), ('merge', 'Fusionne'), ('archive', 'Archive'),
         ('restore', 'Réactive'), ('issue', 'Émet'), ('purge', 'Purge'), ('claim', 'Réserve'), ('read', 'Lit'),
         ('write', 'Écrit'), ('detect', 'Détecte'), ('label', 'Libellé de'), ('init', 'Initialise'), ('fail', 'Lève une erreur')]


FR = {'profile': 'profil', 'my': 'mon', 'application': 'candidature', 'applications': 'candidatures', 'job': 'offre',
      'jobs': 'offres', 'company': 'entreprise', 'companies': 'entreprises', 'user': 'utilisateur', 'users': 'utilisateurs',
      'member': 'membre', 'members': 'membres', 'stage': 'étape', 'stages': 'étapes', 'interview': 'entretien',
      'interviews': 'entretiens', 'evaluation': 'évaluation', 'evaluations': 'évaluations', 'template': 'modèle',
      'templates': 'modèles', 'candidate': 'candidat', 'candidates': 'candidats', 'status': 'statut',
      'visibility': 'visibilité', 'team': 'équipe', 'attempt': 'passage', 'attempts': 'passages', 'answer': 'réponse',
      'answers': 'réponses', 'report': 'signalement', 'reports': 'signalements', 'draft': 'brouillon', 'item': 'élément',
      'items': 'éléments', 'view': 'vue', 'detail': 'détail', 'response': 'réponse', 'request': 'requête', 'own': 'propre',
      'default': 'par défaut', 'tags': 'étiquettes', 'tag': 'étiquette', 'rating': 'note', 'search': 'recherche',
      'history': 'historique', 'image': 'image', 'logo': 'logo', 'banner': 'bannière', 'photo': 'photo', 'file': 'fichier',
      'files': 'fichiers', 'name': 'nom', 'label': 'libellé', 'level': 'niveau', 'score': 'note', 'scores': 'notes',
      'question': 'question', 'questions': 'questions', 'option': 'option', 'options': 'options', 'pipeline': 'pipeline',
      'board': 'tableau', 'list': 'liste', 'lists': 'listes', 'pool': 'vivier', 'talent': 'talent', 'entry': 'entrée',
      'entries': 'entrées', 'notification': 'notification', 'notifications': 'notifications', 'message': 'message',
      'messages': 'messages', 'thread': 'fil', 'role': 'rôle', 'invitation': 'invitation', 'invitations': 'invitations',
      'department': 'département', 'departments': 'départements', 'experience': 'expérience', 'education': 'formation',
      'skill': 'compétence', 'skills': 'compétences', 'language': 'langue', 'languages': 'langues', 'document': 'document',
      'documents': 'documents', 'cv': 'CV', 'email': 'e-mail', 'password': 'mot de passe', 'code': 'code', 'token': 'jeton',
      'page': 'page', 'filters': 'filtres', 'filter': 'filtre', 'date': 'date', 'time': 'heure', 'stats': 'statistiques',
      'saved': 'favori', 'favorite': 'favori', 'test': 'test', 'tests': 'tests', 'grade': 'note', 'note': 'note',
      'notes': 'notes', 'mention': 'mention', 'mentions': 'mentions', 'reason': 'motif', 'form': 'formulaire',
      'add': 'ajout', 'edit': 'modification', 'form': 'formulaire', 'all': 'tout', 'read': 'lu', 'unread': 'non lus',
      'preferences': 'préférences', 'count': 'nombre', 'and': 'et', 'with': 'avec', 'by': 'par', 'for': 'pour', 'of': 'de',
      'to': 'vers', 'in': 'dans', 'new': 'nouveau', 'next': 'suivant', 'previous': 'précédent', 'current': 'actuel'}


def words(name, translate=False):
    ws = [w.lower() for w in re.findall(r'[A-Z]?[a-z0-9]+|[A-Z]+(?![a-z])', name)]
    if translate:
        ws = [FR.get(w, w) for w in ws]
    return ' '.join(ws)


SPECIAL = {
    'toResponse': "Convertit l'entité en objet de réponse (DTO) renvoyé par l'API.",
    'toView': "Convertit l'entité en vue (DTO) pour l'écran.", 'toItem': "Convertit l'entité en ligne de liste (DTO).",
    'toDetail': "Convertit l'entité en vue détaillée (DTO).", 'toSummary': "Convertit l'entité en résumé (DTO).",
    'clean': "Nettoie une saisie : espaces retirés, chaîne vide transformée en null.",
    'find': "Charge l'élément par son identifiant, sinon erreur « introuvable » (404).",
    'profile': "Charge le profil du candidat connecté.", 'bad': "Indique si le champ du formulaire est invalide et déjà touché (affichage de l'erreur).",
    'initials': "Initiales affichées à la place d'une image absente.", 'logoUrl': "Adresse de l'image du logo.",
    'trackBy': "Identifiant de suivi des éléments d'une liste.", 'statusLabel': "Libellé français d'un statut.",
    'typeLabel': "Libellé français d'un type.", 'kindLabel': "Libellé français d'un type d'étape.",
    'formatSize': "Taille d'un fichier en Ko ou Mo.", 'isBlank': "Indique si un texte est vide.",
    'likePattern': "Prépare un motif de recherche LIKE (caractères spéciaux échappés).",
    'fullName': "Prénom et nom.", 'place': "Ville et pays sur une ligne.", 'salary': "Fourchette de salaire mise en forme.",
}


def gloss(name):
    if name in SPECIAL:
        return SPECIAL[name]
    for prefix, verb in VERBS:
        if name == prefix:
            return verb + '.'
        if name.startswith(prefix) and len(name) > len(prefix) and (name[len(prefix)].isupper()):
            return f'{verb} : <i>{esc(words(name[len(prefix):], True))}</i>.'
    return f'<i>{esc(words(name, True))}</i>.'


HTTP_OF = {'ResourceNotFoundException': '404', 'ConflictException': '409', 'BusinessException': '422',
           'ForbiddenActionException': '403', 'IllegalStateException': '500', 'IllegalArgumentException': '400'}


def java_analysis(f, m):
    """Ce que fait le corps : appels aux dépendances, erreurs possibles (avec leur message)."""
    deps = {n: t.split('<')[0] for t, n in f.get('deps', [])}
    calls = []
    for obj, meth in re.findall(r'\b(\w+)\.(\w+)\(', m.get('body', '')):
        if obj in deps:
            c = f'{obj}.{meth}'
            if c not in calls:
                calls.append(c)
    errors = []
    for exc, msg in re.findall(r'new (\w+Exception)\(\s*"((?:[^"\\]|\\.)*)"', m.get('raw', '')):
        e = f"{HTTP_OF.get(exc, exc)} « {msg} »"
        if e not in errors:
            errors.append(e)
    return calls, errors


def ts_analysis(m, deps):
    body = m.get('body', '')
    calls = []
    for obj, meth in re.findall(r'this\.(\w+)\.(\w+)\(', body):
        if obj in deps and meth not in ('set', 'update'):
            c = f'{obj}.{meth}'
            if c not in calls:
                calls.append(c)
    sets = []
    for s, _ in re.findall(r'this\.(\w+)\.(set|update)\(', body):
        if s not in sets:
            sets.append(s)
    nav = re.findall(r"navigate(?:ByUrl)?\(\s*\[?\s*'([^']+)'", body)
    return calls, sets, nav


DERIVED_OPS = [('IgnoreCase', ' (sans tenir compte de la casse)'), ('IsNotNull', ' non vide'), ('IsNull', ' vide'),
               ('NotIn', ' hors d\'une liste'), ('In', ' dans une liste'), ('After', ' postérieur à'),
               ('Before', ' antérieur à'), ('LessThanEqual', ' ≤'), ('LessThan', ' <'), ('GreaterThanEqual', ' ≥'),
               ('GreaterThan', ' >'), ('Between', ' entre deux bornes'), ('True', ' vrai'), ('False', ' faux'),
               ('Containing', ' contenant'), ('StartingWith', ' commençant par'), ('Not', ' différent de')]


def derived(name):
    m = re.match(r'(find|exists|count|delete|existsBy)(First|Top\d*|All)?(?:Distinct)?By(.+)', name)
    if not m:
        return ''
    action = {'find': 'Recherche', 'exists': 'Indique s\'il existe', 'count': 'Compte', 'delete': 'Supprime'}[m.group(1)]
    if m.group(2) in ('First', 'Top'):
        action += ' le premier'
    rest = m.group(3)
    order = ''
    if 'OrderBy' in rest:
        rest, order = rest.split('OrderBy', 1)
        parts = re.findall(r'([A-Z][A-Za-z]*?)(Asc|Desc)(?=[A-Z]|$)', order)
        order = ', triés par ' + ', '.join(f'{words(p)} {"croissant" if d == "Asc" else "décroissant"}' for p, d in parts)
    conds = []
    for c in re.split(r'And(?=[A-Z])', rest):
        op = ''
        for suffix, label in DERIVED_OPS:
            if c.endswith(suffix) and len(c) > len(suffix):
                c, op = c[:-len(suffix)], label
                break
        conds.append(f'{words(c)}{op}')
    return f'{action} les lignes dont : ' + ' et '.join(f'<i>{esc(x)}</i>' for x in conds) + order + '.'


API_DESC = {}
for line in open(ROOT + '/platform-backend/docs/api-descriptions.tsv', encoding='utf-8'):
    if line.strip() and not line.startswith('#'):
        v, p, t = line.rstrip('\n').split('\t', 2)
        API_DESC[f'{v} {p}'] = t


def first_para(doc):
    return doc.split('\n')[0] if doc else ''


def doc_html(doc):
    out = []
    for l in (doc or '').split('\n'):
        out.append(('&nbsp;&nbsp;' if l.startswith('•') else '') + esc(l))
    return '<br/>'.join(out)


# ------------------------------------------------------------------ fiches
FILES = json.load(open(os.path.join(HERE, '.cache', 'files.json'), encoding='utf-8'))
JAVA_SRC = {f['path']: open(ROOT + '/' + f['path'], encoding='utf-8').read() for f in FILES if f['lang'] == 'java'}


# méthode de service → routes qui l'appellent (lu dans le corps des méthodes des contrôleurs)
CALLED_BY = defaultdict(list)
for _f in FILES:
    if _f['lang'] == 'java' and '/controllers/' in _f['path']:
        _deps = {n: t.split('<')[0] for t, n in _f.get('deps', [])}
        for _m in _f.get('methods', []):
            if not _m['route']:
                continue
            _route = re.sub(r'\s+', ' ', _m['route'])
            for _obj, _meth in re.findall(r'\b(\w+)\.(\w+)\(', _m.get('body', '')):
                if _obj in _deps and _route not in CALLED_BY[(_deps[_obj], _meth)]:
                    CALLED_BY[(_deps[_obj], _meth)].append(_route)


def used_by(name, own_path):
    pat = re.compile(r'\b' + re.escape(name) + r'\b')
    users = sorted({os.path.basename(p)[:-5] for p, s in JAVA_SRC.items() if p != own_path and pat.search(s)})
    return users


def key_of(f):
    p = f['path']
    if '/platform/' in p:
        return p.split('/platform/', 1)[1]
    if '/src/' in p:
        return p.split('/src/', 1)[1]
    return p


KIND_FR = {'class': 'classe', 'record': 'record', 'enum': 'énumération', 'interface': 'interface'}


def java_description(f):
    k = key_of(f)
    if f.get('doc'):
        return f['doc']
    if k in D:
        return D[k]
    name = f.get('name', '')
    if '/repositories/' in f['path']:
        ent = re.search(r'(?:JpaRepository|Repository|CrudRepository)<(\w+)', f.get('extends', ''))
        return (f"Accès aux données de l'entité {ent.group(1)}" if ent else "Accès aux données") + \
            " : chaque méthode est une requête, écrite par Spring à partir de son nom ou donnée en JPQL."
    if '/dto/request/' in f['path']:
        return "Données envoyées à l'API (corps de requête). Les annotations de chaque champ sont vérifiées par @Valid " \
               "avant d'entrer dans le contrôleur : une valeur invalide donne une réponse 400 avec le message indiqué."
    if '/dto/response/' in f['path'] or '/dto/' in f['path']:
        return "Données renvoyées par l'API (réponse JSON). Elles sont construites par un service à partir des entités, " \
               "pour n'exposer que les informations utiles à l'écran qui les affiche."
    if '/src/test/' in f['path']:
        return "Tests unitaires."
    return ''


def method_line(f, m):
    mods = ' '.join(x for x in m['mods'] if x in ('public', 'private', 'protected', 'static'))
    params = m['params']
    params = re.sub(r'@\w+(\([^)]*\))?\s*', '', params)
    if len(params) > 90:
        params = params[:87] + '…'
    sig = f"{mods + ' ' if mods else ''}{m['ret']} {m['name']}({params})".strip()
    desc = ''
    if m['route']:
        route = re.sub(r'\s+', ' ', m['route'])
        desc = f"<b>{esc(route)}</b>"
        txt = m['doc'] and first_para(m['doc']) or API_DESC.get(route, '')
        if txt:
            desc += ' : ' + esc(txt)
    elif m['doc']:
        desc = doc_html(m['doc'])
    elif m['query']:
        desc = 'Requête JPQL : ' + code_inline(m['query'][:400])
    elif '/repositories/' in f['path'] and derived(m['name']):
        desc = derived(m['name'])
    elif 'Scheduled' in m['anns']:
        desc = 'Tâche planifiée (exécutée automatiquement selon un horaire).'
    elif 'ExceptionHandler' in m['anns']:
        desc = 'Transforme cette erreur en réponse HTTP.'
    elif 'Bean' in m['anns']:
        desc = 'Déclare un composant créé et partagé par Spring.'
    elif CALLED_BY.get((f.get('name'), m['name'])):
        routes = CALLED_BY[(f.get('name'), m['name'])]
        first = routes[0]
        txt = API_DESC.get(first, '')
        desc = f"Traite la route <b>{esc(first)}</b>" + (f' : {esc(txt)}' if txt else '') + \
            (f" (et {len(routes) - 1} autre(s) route(s))" if len(routes) > 1 else '') + '.'
    else:
        desc = gloss(m['name'])
    calls, errors = java_analysis(f, m)
    extra = []
    if calls and (m['route'] or not m['doc']):
        label = 'Délègue à' if m['route'] else 'Appelle'
        extra.append(f"{label} : " + ', '.join(code_inline(c) for c in calls[:6]) + ('…' if len(calls) > 6 else ''))
    if errors:
        extra.append('Erreurs possibles : ' + ' ; '.join(esc(e) for e in errors[:4]) + (' ; …' if len(errors) > 4 else ''))
    if 'Transactional' in m['anns'] and 'transaction' not in desc.lower():
        desc += ' <font color="#5b6472">(transactionnelle)</font>'
    if extra:
        desc += '<br/><font color="#5b6472">' + '<br/>'.join(extra) + '</font>'
    return [Paragraph(esc(sig), S['sig']), Paragraph(desc, S['sigdoc'])]


def java_entry(f):
    out = []
    title = f"{esc(f.get('name', os.path.basename(f['path'])))} <font color='#5b6472' size='8'>· {KIND_FR.get(f.get('kind'), '')}</font>"
    out.append(Paragraph(title, S['h3']))
    out.append(Paragraph(esc(f['path'].replace('platform-backend/', '')), S['path']))
    desc = java_description(f)
    if desc:
        out.append(Paragraph(doc_html(desc), S['body']))
    anns = [a for a, _ in f.get('annotations', []) if a in ('RestController', 'Service', 'Component', 'Configuration',
                                                            'Entity', 'RestControllerAdvice', 'Profile', 'Order')]
    meta = []
    if anns:
        meta.append('Annotations : ' + ', '.join('@' + a for a in anns))
    if f.get('base'):
        meta.append('Préfixe des routes : ' + code_inline(f['base']))
    if f.get('table'):
        meta.append('Table : ' + code_inline(f['table']))
    if f.get('deps'):
        meta.append('Utilise : ' + ', '.join(esc(t.split('<')[0]) for t, _ in f['deps']))
    if f.get('extends') and '/repositories/' in f['path']:
        meta.append('Hérite de : ' + code_inline(f['extends'].replace('extends ', '')))
    for x in meta:
        out.append(Paragraph(x, S['muted']))
    if f.get('kind') == 'enum' and f.get('values'):
        out.append(Paragraph('Valeurs : ' + ', '.join(code_inline(v) for v, _ in f['values']), S['small']))
    if f.get('kind') == 'record' and f.get('fields'):
        rows = [['Champ', 'Type', 'Règles de validation']]
        for x in f['fields']:
            rules = ', '.join('@' + r for r in x['rules'])
            if x['messages']:
                rules += (' : ' if rules else '') + esc(x['messages'][0])
            rows.append([code_inline(x['name']), code_inline(x['type']), rules])
        out.append(table(rows, [38, 52, 84]))
    elif f.get('table') and f.get('fields'):
        rows = [['Champ (colonne)', 'Type', 'Précisions']]
        for x in f['fields']:
            notes = []
            rel = [a for a in x['anns'] if a in ('Id', 'ManyToOne', 'OneToOne', 'OneToMany', 'ManyToMany',
                                                  'ElementCollection', 'Version', 'Enumerated')]
            if rel:
                notes.append(', '.join('@' + a for a in rel))
            if x['default']:
                notes.append('défaut ' + esc(x['default'][:40]))
            if x['comment']:
                notes.append(esc(x['comment']))
            rows.append([code_inline(x['name']), code_inline(x['type']), ' ; '.join(notes)])
        out.append(table(rows, [40, 48, 86]))
    methods = [m for m in f.get('methods', []) if m['name'] not in ('of',) or True]
    if methods and f.get('kind') != 'record':
        out.append(Paragraph('Méthodes', S['muted']))
        for m in methods:
            out.extend(method_line(f, m))
    elif methods and f.get('kind') == 'record':
        out.append(Paragraph('Méthodes', S['muted']))
        for m in methods:
            out.extend(method_line(f, m))
    if any(s in f['path'] for s in ('/dto/', '/entities/', '/enums/')):
        users = used_by(f.get('name', ''), f['path'])
        if users:
            shown = users[:10]
            out.append(Paragraph('Utilisé par : ' + ', '.join(esc(u) for u in shown)
                                 + (f' et {len(users) - 10} autres' if len(users) > 10 else ''), S['muted']))
    out.append(Spacer(1, 3))
    return out


# --- frontend
BY_PATH = {f['path']: f for f in FILES}


def sibling(f, ext):
    return BY_PATH.get(re.sub(r'\.ts$', ext, f['path']))


def ts_entry(f):
    out = []
    name = f.get('name') or os.path.basename(f['path'])
    kind = {'Component': 'composant', 'Injectable': 'service', 'Directive': 'directive', 'Pipe': 'pipe'}.get(f.get('ng', ''), '')
    if not kind:
        if '/models/' in f['path']:
            kind = 'types'
        elif '/guards/' in f['path']:
            kind = 'gardes de route'
        elif '/interceptors/' in f['path']:
            kind = 'intercepteur'
        elif '/utils/' in f['path']:
            kind = 'fonctions utilitaires'
    out.append(Paragraph(f"{esc(name)} <font color='#5b6472' size='8'>· {kind}</font>", S['h3']))
    out.append(Paragraph(esc(f['path'].replace('plateform-frontend/', '')), S['path']))
    desc = f.get('doc') or D.get(key_of(f), '')
    if desc:
        out.append(Paragraph(doc_html(desc), S['body']))
    meta = []
    if f.get('selector'):
        meta.append('Balise : ' + code_inline('<' + f['selector'] + '>'))
    if f.get('imports'):
        meta.append('Utilise : ' + esc(', '.join(f['imports'])))
    for x in meta:
        out.append(Paragraph(x, S['muted']))
    html = sibling(f, '.html')
    if html or f.get('inline_template'):
        parts = []
        if html:
            if html['h1']:
                parts.append('titre « ' + esc(html['h1'][0][:80]) + ' »')
            if html['h2']:
                parts.append('rubriques : ' + esc(', '.join(h[:50] for h in html['h2'][:8])))
            if html['components']:
                parts.append('composants inclus : ' + ', '.join(code_inline(c) for c in html['components']))
            if html['forms']:
                parts.append(f"{html['forms']} formulaire(s)")
            if html['controls']:
                parts.append('blocs ' + ', '.join('@' + c for c in html['controls']))
            parts.append(f"{html['lines']} lignes")
            out.append(Paragraph('Gabarit (' + esc(os.path.basename(html['path'])) + ') : ' + ' ; '.join(parts) + '.', S['small']))
        else:
            out.append(Paragraph('Gabarit écrit directement dans le fichier (template).', S['small']))
    scss = sibling(f, '.scss')
    if scss:
        out.append(Paragraph(f"Styles ({esc(os.path.basename(scss['path']))}) : {scss['lines']} lignes, {scss['rules']} règles"
                             + (f", {scss['media']} adaptation(s) à la taille d'écran" if scss['media'] else '') + '.', S['small']))
    if f.get('http'):
        out.append(Paragraph('Appels de l\'API', S['muted']))
        rows = [['Verbe', 'Adresse']] + [[v, code_inline(u.strip('`\'').replace('${this.base}', '…').replace('${this.api}', '…'))]
                                          for v, u in f['http']]
        out.append(table(rows, [16, 158]))
    if f.get('interfaces'):
        rows = [['Type', 'Champs']]
        for i in f['interfaces']:
            rows.append([code_inline(i['name']), esc(', '.join(n for n, _ in i['fields']))[:600]])
        for n, v in f.get('types', []):
            rows.append([code_inline(n), code_inline(' '.join(v.split())[:300])])
        out.append(table(rows, [44, 130]))
    groups = defaultdict(list)
    labels = {'signal': 'État (signaux)', 'computed': 'Valeurs dérivées (computed)', 'input': 'Entrées (input)',
              'output': 'Sorties (output)', 'model': 'Liaisons (model)', 'inject': 'Dépendances injectées',
              'viewChild': 'Éléments du gabarit (viewChild)', 'toSignal': 'Valeurs issues d\'un flux (toSignal)',
              'effect': 'Effets'}
    for m in f.get('members', []):
        groups[m['kind']].append(m)
    for k in ('inject', 'input', 'output', 'model', 'signal', 'computed', 'toSignal', 'viewChild', 'effect'):
        if groups.get(k):
            out.append(Paragraph(f"{labels[k]} : " + ', '.join(code_inline(m['name']) for m in groups[k]), S['small']))
    if groups.get('méthode'):
        out.append(Paragraph('Méthodes', S['muted']))
        deps = {x['name'] for x in groups.get('inject', [])}
        for m in groups['méthode']:
            sig = f"{m['name']}({m['params'][:90]})"
            out.append(Paragraph(esc(sig), S['sig']))
            text = doc_html(m['doc']) if m['doc'] else gloss(m['name'])
            calls, sets, nav = ts_analysis(m, deps)
            extra = []
            if calls:
                extra.append('Appelle : ' + ', '.join(code_inline(c) for c in calls[:6]))
            if sets:
                extra.append('Met à jour : ' + ', '.join(code_inline(s) for s in sets[:8]))
            if nav:
                extra.append('Navigue vers : ' + ', '.join(code_inline(n) for n in nav[:3]))
            if extra:
                text += '<br/><font color="#5b6472">' + ' · '.join(extra) + '</font>'
            out.append(Paragraph(text, S['sigdoc']))
    if f.get('routes') and f['path'].endswith('app.routes.ts'):
        out.append(Paragraph('Adresses déclarées : ' + ', '.join(code_inline('/' + r) for r in f['routes'] if r != '**'), S['small']))
    out.append(Spacer(1, 3))
    return out


def sql_entry(f):
    out = [Paragraph(esc(os.path.basename(f['path'])) + " <font color='#5b6472' size='8'>· migration Flyway</font>", S['h3'])]
    if f['comments']:
        out.append(Paragraph(esc(' '.join(f['comments'][:3])), S['body']))
    parts = []
    if f['tables']:
        parts.append('tables créées : ' + ', '.join(code_inline(t) for t in f['tables']))
    if f['alters']:
        parts.append('tables modifiées : ' + ', '.join(code_inline(t) for t in f['alters']))
    if f['indexes']:
        parts.append(f"{f['indexes']} index")
    if f['functions']:
        parts.append('fonctions : ' + ', '.join(code_inline(t) for t in f['functions']))
    if parts:
        out.append(Paragraph(' ; '.join(parts) + '.', S['small']))
    return out


def py_entry(f):
    out = [Paragraph(esc(os.path.basename(f['path'])) + " <font color='#5b6472' size='8'>· script Python</font>", S['h3']),
           Paragraph(esc(f['path'].replace('platform-backend/', '')), S['path'])]
    if f['doc']:
        out.append(Paragraph(doc_html(f['doc']), S['body']))
    if f['checks']:
        out.append(Paragraph(f"{f['checks']} appels à check() (vérifications) dans le script.", S['small']))
    for n, d in f['functions']:
        out.append(Paragraph(esc(n + '()'), S['sig']))
        out.append(Paragraph(esc(' '.join(d.split())) if d else gloss(n), S['sigdoc']))
    return out


# ------------------------------------------------------------------ contenu
def generation_date():
    import datetime
    d = datetime.date.today()
    mois = ['janvier', 'février', 'mars', 'avril', 'mai', 'juin', 'juillet', 'août', 'septembre', 'octobre',
            'novembre', 'décembre']
    return f'{d.day} {mois[d.month - 1]} {d.year}'


def story():
    st = []
    # couverture
    st += [Spacer(1, 60 * mm), P('Guide du code source', 'title'), Spacer(1, 6),
           P('Plateforme de gestion des candidatures et du recrutement', 'subtitle'), Spacer(1, 4),
           P('Ce que fait chaque fichier, et comment fonctionne le code', 'subtitle'), Spacer(1, 30 * mm),
           P('Backend Spring Boot · Frontend Angular · Base PostgreSQL · Tests', 'subtitle'), Spacer(1, 4),
           P('Projet de fin d\'études, IFRI (Université d\'Abomey-Calavi) · document généré le ' + generation_date(), 'subtitle')]
    from reportlab.platypus.doctemplate import NextPageTemplate
    st += [NextPageTemplate('page'), PageBreak()]
    toc = TableOfContents()
    toc.levelStyles = [S['toc0'], S['toc1']]
    st += [P('Sommaire', 'h1'), toc, PageBreak()]

    # ---- lire ce document
    counts = defaultdict(int)
    for f in FILES:
        counts[f['lang']] += 1
    st.append(heading('Comment lire ce document', 0))
    st += [P("Ce guide présente le code de la plateforme en deux temps."),
           P("<b>Le code expliqué</b> (première partie) suit le trajet d'une requête, du navigateur à la base de données, "
             "à travers seize extraits réels du code, recopiés tels quels depuis les fichiers et commentés point par point. "
             "C'est la partie à lire pour comprendre comment l'application fonctionne."),
           P("<b>Les fiches</b> (parties suivantes) décrivent ensuite chaque fichier, dossier par dossier : son rôle, ce qu'il "
             "utilise, ses champs et chacune de ses méthodes. Elles ont été produites à partir du code lui-même (commentaires, "
             "signatures, annotations, routes), complétées à la main pour les fichiers sans commentaire : elles correspondent "
             "donc exactement au code. Quand une méthode n'a pas de commentaire, son rôle est déduit de son nom "
             "(ex. « Renvoie : <i>company id</i> » pour <font face='Code'>getCompanyId</font>)."),
           P(f"Fichiers couverts : {sum(1 for f in FILES if f['lang'] == 'java')} fichiers Java (dont "
             f"{sum(1 for f in FILES if '/src/test/' in f['path'])} de tests), {counts['sql']} migrations SQL, "
             f"{counts['ts']} fichiers TypeScript (avec leurs {counts['html']} gabarits HTML et {counts['scss']} feuilles de "
             f"styles, présentés avec leur composant), {counts['py']} scripts Python de test et de documentation."),
           P("<b>Vocabulaire.</b> <i>Contrôleur</i> : reçoit les requêtes HTTP. <i>Service</i> : contient les règles. "
             "<i>Dépôt (repository)</i> : lit et écrit dans la base. <i>Entité</i> : une table. <i>DTO</i> : les données "
             "échangées avec le navigateur. <i>Composant</i> (Angular) : un morceau d'écran avec son gabarit HTML. "
             "<i>Signal</i> : une valeur qui met l'écran à jour quand elle change. <i>RG1 à RG10</i> : règles de gestion "
             "du cahier des charges (voir docs/TRACABILITE.md)."),
           Spacer(1, 6)]
    st.append(P('Le trajet d\'une requête', 'h2'))
    st.append(table([
        ['Étape', 'Où', 'Rôle'],
        ['1', 'Composant Angular', "L'utilisateur clique ; le composant appelle un service du frontend (core/services)."],
        ['2', 'auth.interceptor.ts', "Ajoute le jeton JWT à la requête HTTP."],
        ['3', 'AuthRateLimitFilter, JwtAuthFilter', "Limite de débit sur /auth ; identification de l'utilisateur à partir du jeton."],
        ['4', 'SecurityConfig', "Vérifie que le rôle a accès à cette famille de routes (sinon 401 ou 403)."],
        ['5', 'Contrôleur', "Valide les données (@Valid) et appelle le service avec l'identité de l'appelant."],
        ['6', 'Service', "Applique les règles (droits fins, RG1 à RG10), dans une transaction."],
        ['7', 'Dépôt et entités', "Lit et écrit dans PostgreSQL (requêtes JPQL)."],
        ['8', 'DTO', "Le service renvoie un objet de réponse ; Spring le transforme en JSON."],
        ['9', 'Après validation', "Les e-mails et notifications prévus partent une fois la transaction enregistrée."],
        ['10', 'Composant Angular', "Le signal reçoit la réponse et l'écran se met à jour."],
    ], [12, 50, 112]))
    st.append(PageBreak())

    # ---- code expliqué
    st.append(heading('Partie 1 · Le code expliqué', 0))
    st.append(P("Seize extraits, du démarrage du serveur jusqu'à l'écran. Le code est recopié depuis les fichiers au "
                "moment de la création de ce document."))
    for title, intro, code, lang, points in explain.chapters():
        block = [heading(esc(title), 1), P(esc(intro)), code_block(code), Spacer(1, 3)]
        st.append(CondPageBreak(60 * mm))
        st += block
        for p in points:
            st.append(Paragraph(esc(p), S['point'], bulletText='•'))
        st.append(Spacer(1, 6))
    st.append(PageBreak())

    # ---- backend
    from descriptions import SECTIONS
    java = [f for f in FILES if f['lang'] == 'java' and '/src/main/' in f['path']]
    st.append(heading('Partie 2 · Backend (Java, Spring Boot)', 0))
    st.append(P("Code dans platform-backend/src/main/java/platform/, rangé par rôle. Les fiches suivent l'ordre du trajet "
                "d'une requête : configuration et sécurité, contrôleurs, services, dépôts, entités, DTO."))
    for _, folder, title, intro in SECTIONS:
        if folder:
            group = [f for f in java if f['path'].split('/platform/')[1].startswith(folder + '/')]
        else:
            group = [f for f in java if '/' not in f['path'].split('/platform/')[1]]
        if folder == 'dto':
            subs = [('dto/request/', 'DTO de requête (données reçues)'), ('dto/response/', 'DTO de réponse (données renvoyées)')]
        else:
            subs = [(None, None)]
        st.append(CondPageBreak(40 * mm))
        st.append(heading(f"{title} <font size='9' color='#5b6472'>({len(group)} fichiers)</font>", 1))
        if intro:
            st.append(P(intro))
        for sub, label in subs:
            items = [f for f in group if sub is None or sub in f['path']]
            if label:
                st.append(P(f"<b>{label}</b> · {len(items)} fichiers", 'body'))
            for f in sorted(items, key=lambda x: x.get('name', '').lower()):
                e = java_entry(f)
                st.append(KeepTogether(e[:4]))
                st += e[4:]
    st.append(PageBreak())

    # ---- base de données
    st.append(heading('Partie 3 · Base de données (migrations Flyway)', 0))
    st.append(P("Dossier platform-backend/src/main/resources/db/migration. Chaque fichier V&lt;n&gt;__description.sql est "
                "exécuté une seule fois, dans l'ordre, au démarrage du backend ; la table flyway_schema_history garde la "
                "trace des migrations appliquées. On ne modifie jamais une migration déjà appliquée : on en ajoute une nouvelle."))
    for f in sorted([f for f in FILES if f['lang'] == 'sql'], key=lambda x: int(re.search(r'V(\d+)', x['path']).group(1))):
        st.append(KeepTogether(sql_entry(f)))
    st.append(PageBreak())

    # ---- frontend
    st.append(heading('Partie 4 · Frontend (Angular)', 0))
    st.append(P("Code dans plateform-frontend/src. Chaque écran est un composant TypeScript accompagné de son gabarit "
                "HTML et de sa feuille de styles (résumés dans la fiche du composant)."))
    ts = [f for f in FILES if f['lang'] == 'ts']

    def area(f):
        k = key_of(f)
        if k.startswith('core/'):
            return 'core/' + k.split('/')[1]
        if k.startswith('app/features/'):
            return 'app/features/' + k.split('/')[2]
        if k.startswith('app/shared/'):
            return 'app/shared'
        if k.startswith('app/layout/'):
            return 'app/layout'
        return 'racine'
    AREA_TITLE = {
        'racine': ("Démarrage et routes", "Point d'entrée, configuration, table des routes et composant racine."),
        'core/services': ("Services du frontend (core/services)", "Un service par domaine : il appelle l'API et, pour certains, garde un état partagé dans des signaux."),
        'core/models': ("Types de données (core/models)", "Interfaces TypeScript qui décrivent exactement les JSON échangés avec l'API, et libellés français des valeurs."),
        'core/guards': ("Gardes de route (core/guards)", "Décident si une page peut s'afficher selon la connexion et le rôle."),
        'core/interceptors': ("Intercepteurs HTTP (core/interceptors)", "Fonctions exécutées autour de chaque appel HTTP."),
        'core/utils': ("Outils (core/utils)", "Petites fonctions partagées."),
        'app/layout': ("Mise en page (app/layout)", "Éléments présents sur toutes les pages."),
        'app/shared': ("Composants partagés (app/shared)", "Briques réutilisées par plusieurs écrans : graphiques, calendrier, messagerie, listes de référentiels…"),
        'app/features/public': ("Pages publiques", "Accessibles sans connexion."),
        'app/features/auth': ("Authentification", "Inscription, connexion, codes, mot de passe, invitation."),
        'app/features/home': ("Accueil", ""),
        'app/features/space': ("Espace de l'utilisateur", ""),
        'app/features/candidate': ("Espace candidat", "Réservé au rôle CANDIDAT."),
        'app/features/company': ("Espace entreprise", "Réservé aux membres d'une entreprise ; certaines actions selon le rôle."),
        'app/features/admin': ("Espace super administrateur", ""),
        'app/features/notifications': ("Notifications", ""),
        'app/features/legal': ("Pages légales", ""),
    }
    order = ['racine', 'core/services', 'core/models', 'core/guards', 'core/interceptors', 'core/utils', 'app/layout',
             'app/shared', 'app/features/public', 'app/features/auth', 'app/features/home', 'app/features/space',
             'app/features/candidate', 'app/features/company', 'app/features/admin', 'app/features/notifications',
             'app/features/legal']
    groups = defaultdict(list)
    for f in ts:
        groups[area(f)].append(f)
    for a in order + sorted(set(groups) - set(order)):
        if not groups.get(a):
            continue
        title, intro = AREA_TITLE.get(a, (a, ''))
        st.append(CondPageBreak(40 * mm))
        st.append(heading(f"{title} <font size='9' color='#5b6472'>({len(groups[a])} fichiers)</font>", 1))
        if intro:
            st.append(P(intro))
        for f in sorted(groups[a], key=lambda x: x['path']):
            entry = ts_entry(f)
            st.append(KeepTogether(entry[:4]))
            st += entry[4:]
    styles = BY_PATH.get('plateform-frontend/src/styles.scss')
    if styles:
        st.append(Paragraph("styles.scss <font color='#5b6472' size='8'>· styles globaux</font>", S['h3']))
        st.append(P(f"Styles communs à toute l'application ({styles['lines']} lignes) : mise en page des pages et des cartes, "
                    "formulaires, tableaux (défilants sur petit écran), badges de statut, et adaptations aux petits écrans "
                    "et aux écrans tactiles (cibles de 44 px)."))
    st.append(PageBreak())

    # ---- tests
    st.append(heading('Partie 5 · Tests et outils', 0))
    st.append(heading('Tests unitaires (JUnit 5, Mockito)', 1))
    st.append(P("Dans platform-backend/src/test/java : ils vérifient la logique pure, sans base de données ni serveur. "
                "Lancement : mvn test. Chaque méthode @Test est un cas, décrit par son @DisplayName."))
    for f in [f for f in FILES if '/src/test/' in f['path']]:
        e = java_entry(f)
        st.append(KeepTogether(e[:4]))
        st += e[4:]
    st.append(heading('Tests de bout en bout et scripts (Python)', 1))
    st.append(P("Dans platform-backend/tests-e2e : ils appellent l'API d'un vrai backend, sur un schéma de test séparé "
                "(platform_verif). docs/generate_api_md.py produit la liste des endpoints (docs/API.md)."))
    for f in [f for f in FILES if f['lang'] == 'py']:
        e = py_entry(f)
        st.append(KeepTogether(e[:4]))
        st += e[4:]

    # ---- annexe : fichiers de configuration
    st.append(PageBreak())
    st.append(heading('Annexe · Fichiers de configuration', 0))
    rows = [['Fichier', 'Rôle'],
            ['platform-backend/pom.xml', "Projet Maven : version de Java (21) et de Spring Boot (3.3), dépendances (web, sécurité, JPA, "
             "Flyway, PostgreSQL, JWT, Apache POI, PDFBox, springdoc), encodage des .properties, exclusion des secrets locaux du .jar."],
            ['src/main/resources/application.properties', "Réglages du backend : port et préfixe /app, base de données, Flyway, "
             "taille des fichiers, SMTP, JWT, CORS, compression, messages d'erreur sans détail technique ; chaque valeur sensible "
             "vient d'une variable d'environnement."],
            ['application-prod.properties', "Profil prod : vrais e-mails, Swagger fermé, adresse IP réelle derrière un proxy."],
            ['application-local.properties', "Secrets du poste de développement (mot de passe de la base, secret JWT) : ignoré par git et exclu du .jar."],
            ['.env.example', "Liste commentée de toutes les variables d'environnement à définir sur un serveur."],
            ['plateform-frontend/package.json', "Dépendances du frontend (Angular 21, Angular CDK, RxJS, TypeScript) et commandes npm."],
            ['angular.json', "Configuration de la compilation Angular : budgets de taille, styles globaux, environnement de développement."],
            ['src/environments/*.ts', "Adresse de l'API : localhost:8087 en développement, /app/api en production."],
            ['src/index.html', "Page HTML unique qui charge l'application (langue, viewport pour mobile)."],
            ['tsconfig*.json', "Options du compilateur TypeScript (mode strict)."],
            ['.gitignore', "Fichiers exclus de git : compilations, dépendances, secrets, fichiers déposés par les utilisateurs."]]
    st.append(table(rows, [52, 122]))
    return st


def main():
    doc = Doc(OUT)
    doc.multiBuild(story())
    print(OUT)


if __name__ == '__main__':
    main()
