"""
Outils communs des tests de bout en bout (11.4).

Les tests appellent l'API réelle d'un backend lancé sur un schéma de test (par défaut « platform_verif »),
jamais sur le schéma de travail. Configuration par variables d'environnement (valeurs par défaut entre crochets) :

  E2E_API            URL de l'API                         [http://localhost:8099/app/api]
  E2E_BACKEND_LOG    journal du backend (codes e-mail)    [tests-e2e/out/backend.log]
  E2E_SCHEMA         schéma de test                       [platform_verif]
  E2E_DB_HOST / E2E_DB_PORT / E2E_DB_NAME / E2E_DB_USER   [127.0.0.1 / 5432 / platform_db / postgres]
  E2E_DB_PASSWORD    mot de passe ; à défaut, lu dans src/main/resources/application-local.properties
  E2E_PSQL           chemin de psql                       [psql, ou l'installation PostgreSQL 18 de Windows]
  E2E_AUTH_LIMIT     limite de débit des routes /auth du backend lancé  [1000]

Le backend doit tourner en mode développement (platform.auth.dev-mode=true) : les e-mails, dont les codes
de vérification et les liens de test, sont alors écrits dans son journal, que les tests lisent.
"""
import json, os, re, shutil, subprocess, sys, time, uuid, urllib.request, urllib.error

sys.stdout.reconfigure(encoding='utf-8')

HERE = os.path.dirname(os.path.abspath(__file__))
BACKEND = os.path.dirname(HERE)
OUT = os.path.join(HERE, 'out')
API = os.environ.get('E2E_API', 'http://localhost:8099/app/api')
LOG = os.environ.get('E2E_BACKEND_LOG', os.path.join(OUT, 'backend.log'))
SCHEMA = os.environ.get('E2E_SCHEMA', 'platform_verif')
def _auth_limit():
    if os.environ.get('E2E_AUTH_LIMIT'):
        return int(os.environ['E2E_AUTH_LIMIT'])
    path = os.path.join(OUT, 'auth_limit')                 # écrit par start-backend.sh
    return int(open(path).read().strip()) if os.path.exists(path) else 1000


AUTH_LIMIT = _auth_limit()
LOCAL_PROPS = os.path.join(BACKEND, 'src', 'main', 'resources', 'application-local.properties')

RUN = 'r' + uuid.uuid4().hex[:6]          # suffixe unique : chaque exécution crée ses propres comptes et données
results = []

if SCHEMA in ('platform', 'public'):
    sys.exit(f"E2E_SCHEMA={SCHEMA} : les tests ne doivent jamais tourner sur le schéma de travail.")


# =================== Vérifications ===================

def check(name, cond, detail=''):
    results.append((name, bool(cond), detail))
    print(('OK   ' if cond else 'FAIL ') + name + (('  -> ' + str(detail)[:300]) if (detail and not cond) else ''))
    return cond


def skip(name, reason):
    print(f'SKIP {name} ({reason})')


def finish():
    """Résumé et code de sortie (0 : tout est vert)."""
    fails = [x for x in results if not x[1]]
    print(f'\n{len(results) - len(fails)}/{len(results)} vérifications réussies')
    for name, _, detail in fails:
        print('ÉCHEC :', name, '\n   ', str(detail)[:1500])
    sys.exit(1 if fails else 0)


# =================== HTTP ===================

def req(method, path, token=None, body=None, raw=False, multipart=None):
    """Appel JSON (ou multipart) ; renvoie (statut, corps décodé)."""
    headers, data = {}, None
    if multipart is not None:
        boundary = 'B' + uuid.uuid4().hex
        parts = [f'--{boundary}\r\nContent-Disposition: form-data; name="{n}"\r\nContent-Type: {t}\r\n\r\n'.encode() + c + b'\r\n'
                 for n, (t, c) in multipart.items()]
        data = b''.join(parts) + f'--{boundary}--\r\n'.encode()
        headers['Content-Type'] = 'multipart/form-data; boundary=' + boundary
    elif body is not None:
        data = json.dumps(body).encode()
        headers['Content-Type'] = 'application/json'
    if token:
        headers['Authorization'] = 'Bearer ' + token
    r = urllib.request.Request(API + path, data=data, method=method, headers=headers)
    try:
        with urllib.request.urlopen(r) as resp:
            txt = resp.read().decode()
            return resp.status, (json.loads(txt) if txt and not raw else txt)
    except urllib.error.HTTPError as e:
        txt = e.read().decode(errors='replace')
        try:
            return e.code, json.loads(txt)
        except Exception:
            return e.code, txt


def get_binary(path, token):
    """Téléchargement (CSV, Excel, PDF) : renvoie (statut, en-têtes, octets)."""
    r = urllib.request.Request(API + path, headers={'Authorization': 'Bearer ' + token} if token else {})
    try:
        with urllib.request.urlopen(r) as resp:
            return resp.status, resp.headers, resp.read()
    except urllib.error.HTTPError as e:
        return e.code, e.headers, e.read()


def backend_up():
    try:
        return req('GET', '/public/referentials/VILLE')[0] == 200
    except Exception:
        return False


# =================== Journal du backend (e-mails en mode développement) ===================

def log_text():
    with open(LOG, encoding='utf-8', errors='replace') as f:
        return f.read()


def last_mail_for(email):
    t = log_text()
    i = t.rfind('E-mail pour ' + email)
    return t[i:i + 4000] if i >= 0 else ''


def code_for(email):
    for _ in range(20):
        m = re.search(r'code de v\S+ est : (\d{6})', last_mail_for(email))
        if m:
            return m.group(1)
        time.sleep(0.5)
    return None


# =================== Base de test ===================

def _db_password():
    if os.environ.get('E2E_DB_PASSWORD'):
        return os.environ['E2E_DB_PASSWORD']
    if os.path.exists(LOCAL_PROPS):
        with open(LOCAL_PROPS, encoding='latin-1') as f:
            for line in f:
                if line.startswith('spring.datasource.password='):
                    return line.split('=', 1)[1].strip()
    return ''


def _psql_path():
    if os.environ.get('E2E_PSQL'):
        return os.environ['E2E_PSQL']
    return shutil.which('psql') or r'C:\Program Files\PostgreSQL\18\bin\psql.exe'


def psql(sql):
    """SQL sur le schéma de test uniquement (search_path fixé) : (code retour, sortie, erreurs)."""
    env = dict(os.environ, PGPASSWORD=_db_password(), PGCLIENTENCODING='UTF8')
    cmd = [_psql_path(), '-h', os.environ.get('E2E_DB_HOST', '127.0.0.1'), '-p', os.environ.get('E2E_DB_PORT', '5432'),
           '-U', os.environ.get('E2E_DB_USER', 'postgres'), '-d', os.environ.get('E2E_DB_NAME', 'platform_db'),
           '-v', 'ON_ERROR_STOP=1', '-tA', '-c', f'SET search_path TO {SCHEMA}', '-c', sql]
    out = subprocess.run(cmd, env=env, capture_output=True, text=True, encoding='utf-8')
    # « SET » est la réponse de la première commande : on ne garde que celle de la requête
    lines = [l for l in out.stdout.strip().splitlines() if l != 'SET']
    return out.returncode, '\n'.join(lines), out.stderr.strip()


# =================== Comptes ===================

def superadmin():
    """Identifiants du super administrateur de test (variables d'environnement, ou out/superadmin.txt)."""
    if os.environ.get('SUPERADMIN_EMAIL') and os.environ.get('SUPERADMIN_PASSWORD'):
        return os.environ['SUPERADMIN_EMAIL'], os.environ['SUPERADMIN_PASSWORD']
    with open(os.path.join(OUT, 'superadmin.txt'), encoding='utf-8') as f:
        return tuple(f.read().split())


def superadmin_token():
    mail, pwd = superadmin()
    s, r = req('POST', '/auth/login', body={'email': mail, 'password': pwd})
    if s != 200:
        sys.exit(f'Connexion du super administrateur impossible ({s}) : le backend a-t-il été lancé par start-backend.sh ?')
    return r['accessToken']


def register_and_login(kind, first, last, email, extra=None):
    body = {'firstName': first, 'lastName': last, 'email': email, 'password': 'Secret123', 'acceptTerms': True}
    body.update(extra or {})
    s, r = req('POST', f'/auth/register/{kind}', body=body)
    check(f'inscription {kind} ({email})', s in (200, 201), r)
    s, r = req('POST', '/auth/verify-email', body={'email': email, 'code': code_for(email)})
    check(f'vérification e-mail {kind}', s in (200, 204), r)
    s, r = req('POST', '/auth/login', body={'email': email, 'password': 'Secret123'})
    check(f'connexion {kind}', s == 200 and r.get('accessToken'), r)
    return r.get('accessToken') if isinstance(r, dict) else None


def validated_company(tag, first='Ida'):
    """Entreprise inscrite puis validée par le super administrateur ; renvoie (jeton, id)."""
    token = register_and_login('company', first, tag, f'{tag.lower()}.{RUN}@verif.test', {'companyName': f'{tag} SA {RUN}'})
    sa = superadmin_token()
    cid = req('GET', f'/admin/companies?q={tag}%20SA%20{RUN}', sa)[1]['content'][0]['id']
    req('PUT', f'/admin/companies/{cid}/status', sa, {'status': 'VALIDEE'})
    return token, cid


JOB = {'title': 'Poste', 'description': 'Poste de test', 'contractType': 'CDI', 'city': 'Cotonou', 'country': 'Bénin',
       'positionsCount': 1, 'skills': ['Java']}


def published_job(token, title='Poste', **fields):
    s, j = req('POST', '/company/jobs', token, {**JOB, 'title': title, **fields})
    req('PUT', f'/company/jobs/{j["id"]}/status', token, {'status': 'PUBLIEE'})
    return j['id']


def manual_application(token, job_id, first, last, email, source='COOPTATION'):
    data = {'firstName': first, 'lastName': last, 'email': email, 'source': source, 'consent': True}
    s, r = req('POST', f'/company/jobs/{job_id}/applications', token, multipart={'data': ('application/json', json.dumps(data).encode())})
    check(f'ajout manuel {email}', s in (200, 201), r)
    return r.get('applicationId') if isinstance(r, dict) else None


if not backend_up():
    sys.exit(f'Backend injoignable sur {API} : lancez d\'abord tests-e2e/start-backend.sh (voir README.md).')
