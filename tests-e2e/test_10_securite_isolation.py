"""Contrôle d'accès systématique, isolation, limite de débit (11.1, 11.2)."""
import io, json, os, re, sys, time, zipfile, urllib.request, urllib.error
from datetime import date, datetime, timedelta

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from common import *  # noqa: E402,F401,F403


from inventory import endpoints  # noqa: E402
ENDPOINTS = endpoints()
zone = lambda p: p.split('/')[2]

sa_mail, sa_pwd = superadmin()
sa = req('POST', '/auth/login', body={'email': sa_mail, 'password': sa_pwd})[1]['accessToken']

def company(tag):
    token = register_and_login('company', 'Ida', tag, f'{tag.lower()}.{RUN}@verif.test', {'companyName': f'{tag} SA {RUN}'})
    cid = req('GET', f'/admin/companies?q={tag}%20SA%20{RUN}', sa)[1]['content'][0]['id']
    req('PUT', f'/admin/companies/{cid}/status', sa, {'status': 'VALIDEE'})
    return token

JOB = {'title': 'Poste', 'description': 'x', 'contractType': 'CDI', 'city': 'Cotonou', 'country': 'Bénin', 'positionsCount': 1, 'skills': ['Java']}
A, B = company('Alpha'), company('Beta')
ca_mail = f'ca.{RUN}@verif.test'
CA = register_and_login('candidate', 'Cla', 'Alpha', ca_mail)
CB = register_and_login('candidate', 'Cle', 'Beta', f'cb.{RUN}@verif.test')

# ---------- données de A ----------
ids = {}
ids['job'] = req('POST', '/company/jobs', A, JOB)[1]['id']
req('PUT', f'/company/jobs/{ids["job"]}/status', A, {'status': 'PUBLIEE'})
data = {'firstName': 'Cla', 'lastName': 'Alpha', 'email': ca_mail, 'source': 'COOPTATION', 'consent': True}
ids['app'] = req('POST', f'/company/jobs/{ids["job"]}/applications', A, multipart={'data': ('application/json', json.dumps(data).encode())})[1]['applicationId']
stages = req('GET', f'/company/jobs/{ids["job"]}/pipeline', A)[1]
ids['stage'] = next(s['id'] for s in stages if s['kind'] == 'STANDARD')
part = req('GET', f'/company/applications/{ids["app"]}/interviews/participants', A)[1][0]['id']
starts = (datetime.now() + timedelta(days=4)).replace(hour=10, minute=0, second=0, microsecond=0).strftime('%Y-%m-%dT%H:%M:%S')
ids['interview'] = req('POST', f'/company/applications/{ids["app"]}/interviews', A,
                       {'type': 'VISIO', 'startsAt': starts, 'durationMinutes': 30, 'meetingUrl': 'https://v.example/x', 'participantIds': [part]})[1]['id']
ids['evaluation'] = req('POST', f'/company/applications/{ids["app"]}/evaluations', A, {'templateId': None, 'interviewId': None})[1]['id']
ids['template'] = req('GET', '/company/evaluation-templates', A)[1][0]['id']
ids['question'] = req('POST', '/company/test-questions', A, {'type': 'TEXTE', 'statement': 'Q ?', 'points': 1, 'options': []})[1]['id']
ids['test'] = req('POST', '/company/tests', A, {'title': 'T', 'durationMinutes': 10, 'questionIds': [ids['question']]})[1]['id']
ids['attempt'] = req('POST', f'/company/applications/{ids["app"]}/tests', A, {'testId': ids['test'], 'deadlineDays': 3})[1]['id']
s, note = req('POST', f'/company/applications/{ids["app"]}/notes', A, {'content': 'NOTE A', 'mentionIds': []})
ids['note'] = note.get('id') if isinstance(note, dict) else None
req('POST', f'/company/applications/{ids["app"]}/messages', A, {'body': 'Message de A'})
ids['entry'] = req('POST', '/company/talent-pool', A, {'applicationId': ids['app'], 'note': 'NOTE VIVIER A'})[1]['entryId']
ids['list'] = req('POST', '/company/talent-lists', A, {'name': 'Liste A'})[1][0]['id']
s, skill = req('POST', '/candidate/skills', CA, {'name': f'Rust-{RUN}', 'level': 'AVANCE'})
ids['skill'] = skill['id']
s, members = req('GET', '/company/members', A)
ids['member'] = members[0]['id']
check('données de l’entreprise A créées', all(ids.get(k) for k in ('job', 'app', 'interview', 'evaluation', 'attempt', 'note', 'entry', 'list', 'skill')), ids)

SEGMENT = {'applications': 'app', 'jobs': 'job', 'tests': 'test', 'test-questions': 'question', 'evaluation-templates': 'template',
           'notes': 'note', 'members': 'member', 'skills': 'skill', 'talent-pool': 'entry', 'talent-pools': 'entry'}
VARS = {'applicationId': 'app', 'jobId': 'job', 'interviewId': 'interview', 'evaluationId': 'evaluation', 'attemptId': 'attempt',
        'noteId': 'note', 'entryId': 'entry', 'listId': 'list', 'userId': 'member'}

def fill(path, default=None):
    out = path
    for m in re.finditer(r'([\w-]+)/\{(\w+)\}', path):
        seg, var = m.groups()
        key = VARS.get(var) or (SEGMENT.get(seg) if var == 'id' else None)
        value = ids.get(key) if key else None
        if var == 'kind': value = 'VILLE'
        if var == 'type': value = 'REJET'
        if var == 'token': value = 'x' * 43
        out = out.replace('{' + var + '}', str(value if value is not None else (default or 999999)), 1)
    # variables restantes (ex. {id} précédé d'une autre variable) : identifiant neutre, jamais d'accolade dans l'URL
    out = re.sub(r'\{id\}', str(default or 999999), out)
    out = re.sub(r'\{kind\}', 'VILLE', out)
    return out

def call(verb, path, token, body=None):
    s, r = req(verb, path.replace('/api', '', 1), token, body if verb in ('POST', 'PUT') else None)
    return s

# ---------- 1. sans jeton : tout ce qui n'est pas public est refusé (401) ----------
leaks = []
for p, verb, ctrl, name, ident in ENDPOINTS:
    if zone(p) in ('public', 'auth'): continue
    s = call(verb, fill(p, 1), None, {})
    if s != 401: leaks.append((verb, p, s))
check(f'sans jeton : {sum(1 for e in ENDPOINTS if zone(e[0]) not in ("public", "auth"))} endpoints protégés → 401', not leaks, leaks[:10])

# ---------- 2. mauvais rôle → 403 ----------
leaks = []
for p, verb, *_ in ENDPOINTS:
    z = zone(p)
    tokens = {'company': [CA], 'admin': [CA, A], 'candidate': [A]}.get(z, [])
    for t in tokens:
        s = call(verb, fill(p, 1), t, {})
        if s != 403: leaks.append((verb, p, 'candidat' if t == CA else 'entreprise', s))
check('mauvais rôle (candidat → entreprise/admin, entreprise → candidat/admin) → 403', not leaks, leaks[:10])

# ---------- 3a. entreprise B sur les identifiants de A : lectures et suppressions ----------
leaks = []
tested = 0
for p, verb, *_ in ENDPOINTS:
    if zone(p) != 'company' or '{' not in p or verb not in ('GET', 'DELETE'): continue
    if '{type}' in p: continue                                    # modèles d'e-mails : propres à chaque entreprise par construction
    tested += 1
    s = call(verb, fill(p), B)
    if s < 400 or s >= 500: leaks.append((verb, p, s))
check(f'entreprise B → identifiants de A : {tested} lectures/suppressions refusées', not leaks, leaks)

# ---------- 3b. entreprise B : modifications avec des corps valides ----------
b_job = req('POST', '/company/jobs', B, JOB)[1]['id']
req('PUT', f'/company/jobs/{b_job}/status', B, {'status': 'PUBLIEE'})
b_part = req('GET', '/company/members', B)[1][0]['id']
app, job = ids['app'], ids['job']
attacks = [
    ('PUT', f'/company/jobs/{job}', JOB),
    ('PUT', f'/company/jobs/{job}/status', {'status': 'SUSPENDUE'}),
    ('POST', f'/company/jobs/{job}/duplicate', None),
    ('PUT', f'/company/jobs/{job}/pipeline', {'stages': [{'id': x['id'], 'name': x['name'], 'color': x['color']} for x in stages]}),
    ('PUT', f'/company/applications/{app}/stage', {'stageId': ids['stage']}),
    ('POST', f'/company/applications/{app}/interviews', {'type': 'VISIO', 'startsAt': starts, 'durationMinutes': 30,
                                                        'meetingUrl': 'https://v.example/y', 'participantIds': [b_part]}),
    ('POST', f'/company/applications/{app}/interviews/{ids["interview"]}/cancel', {'version': 0, 'reason': 'x'}),
    ('POST', f'/company/applications/{app}/messages', {'body': 'intrusion'}),
    ('POST', f'/company/applications/{app}/notes', {'content': 'intrusion', 'mentionIds': []}),
    ('POST', f'/company/applications/{app}/tests', {'testId': ids['test'], 'deadlineDays': 3}),
    ('POST', f'/company/applications/{app}/evaluations', {'templateId': None, 'interviewId': None}),
    ('PUT', f'/company/applications/{app}/evaluations/{ids["evaluation"]}', {'version': 0, 'opinion': None, 'comment': None, 'scores': []}),
    ('PUT', f'/company/test-questions/{ids["question"]}', {'type': 'TEXTE', 'statement': 'x', 'points': 1, 'options': []}),
    ('PUT', f'/company/tests/{ids["test"]}', {'title': 'x', 'durationMinutes': 10, 'questionIds': [ids['question']]}),
    ('POST', '/company/talent-pool', {'applicationId': app}),
    ('PUT', f'/company/talent-pool/{ids["entry"]}', {'note': 'intrusion'}),
    ('POST', f'/company/talent-pool/{ids["entry"]}/propose', {'jobId': b_job}),
    ('PUT', f'/company/talent-lists/{ids["list"]}/members/{ids["entry"]}', None),
    ('POST', f'/company/jobs/{b_job}/applications/bulk-message', {'applicationIds': [app], 'body': 'intrusion'}),
    ('POST', f'/company/jobs/{job}/applications/bulk-move', {'applicationIds': [app], 'stageId': ids['stage']}),
    ('PUT', f'/company/members/{ids["member"]}/role', {'role': 'RECRUTEUR'}),
]
leaks = []
for verb, path, body in attacks:
    s, r = req(verb, path, B, body)
    ok = s in (403, 404) or (path.endswith('bulk-message') and s == 200 and r.get('sent') == 0)
    if not ok: leaks.append((verb, path, s, str(r)[:120]))
check(f'entreprise B : {len(attacks)} modifications ciblant A refusées', not leaks, leaks)
s, r = req('GET', f'/company/jobs/{b_job}/applications/compare?ids={app},{app}', B)
check('comparaison avec des candidatures de A refusée', s in (404, 422), (s, r))

# ---------- 4. candidat B sur les données du candidat A ----------
attacks = [
    ('GET', f'/candidate/applications/{app}', None),
    ('GET', f'/candidate/applications/{app}/messages', None),
    ('POST', f'/candidate/applications/{app}/messages', {'body': 'intrusion'}),
    ('GET', f'/candidate/applications/{app}/interviews', None),
    ('POST', f'/candidate/applications/{app}/interviews/{ids["interview"]}/response', {'version': 0, 'response': 'REFUSE'}),
    ('POST', f'/candidate/applications/{app}/withdraw', None),
    ('PUT', f'/candidate/skills/{ids["skill"]}', {'name': 'x', 'level': 'DEBUTANT'}),
    ('DELETE', f'/candidate/skills/{ids["skill"]}', None),
    ('DELETE', f'/candidate/talent-pools/{ids["entry"]}', None),
]
leaks = [(v, p, s) for v, p, b in attacks for s in [req(v, p, CB, b)[0]] if s not in (403, 404)]
check(f'candidat B : {len(attacks)} accès aux données du candidat A refusés', not leaks, leaks)

# ---------- 5. les données de A sont intactes ----------
j = req('GET', f'/company/jobs/{job}', A)[1]
d = req('GET', f'/company/applications/{app}', A)[1]
th = req('GET', f'/company/applications/{app}/messages', A)[1]
pool = req('GET', '/company/talent-pool', A)[1]
check('données de A intactes après les attaques',
      j['status'] == 'PUBLIEE' and d['status'] == 'RECUE' and len(th['messages']) == 1
      and next(x for x in pool['content'] if x['entryId'] == ids['entry'])['note'] == 'NOTE VIVIER A'
      and [s['name'] for s in req('GET', '/candidate/skills', CA)[1]] == [f'Rust-{RUN}'],
      (j.get('status'), d.get('status'), len(th.get('messages', []))))

# ---------- 6. limite de débit sur l'authentification ----------
if AUTH_LIMIT > 50:
    skip('limite de débit des routes /auth', f'backend lancé avec une limite de {AUTH_LIMIT} ; relancer avec start-backend.sh --strict')
else:
    codes = [req('POST', '/auth/login', body={'email': f'brute.{RUN}@verif.test', 'password': 'x'})[0] for _ in range(AUTH_LIMIT + 5)]
    first = codes.index(429) if 429 in codes else None
    # le script a déjà fait quelques connexions sur cette route dans la même minute
    check(f'limite de débit : 429 au-delà de {AUTH_LIMIT} tentatives par minute et par route',
          first is not None and AUTH_LIMIT - 8 <= first <= AUTH_LIMIT and all(c == 429 for c in codes[first:]), codes)

finish()
