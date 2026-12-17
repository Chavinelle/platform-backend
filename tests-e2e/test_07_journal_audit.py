"""Journal d'audit et sa protection en base (10.5)."""
import io, json, os, re, sys, time, zipfile, urllib.request, urllib.error
from datetime import date, datetime, timedelta

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from common import *  # noqa: E402,F401,F403


sa_mail, sa_pwd = superadmin()
sa = req('POST', '/auth/login', body={'email': sa_mail, 'password': sa_pwd})[1]['accessToken']

def get_binary(path, token):
    r = urllib.request.Request(API + path, headers={'Authorization': 'Bearer ' + token})
    try:
        with urllib.request.urlopen(r) as resp:
            return resp.status, resp.read()
    except urllib.error.HTTPError as e:
        return e.code, e.read()

def entries(**params):
    q = '&'.join(f'{k}={v}' for k, v in params.items())
    s, r = req('GET', f'/admin/audit?size=100&{q}', sa)
    return r['content'] if s == 200 else []

boss_mail = f'audit.{RUN}@verif.test'
boss = register_and_login('company', 'Ola', 'Audit', boss_mail, {'companyName': f'Audit SA {RUN}'})
e = entries(action='CONNEXION', actor=boss_mail)
check('connexion réussie journalisée', len(e) == 1 and e[0]['actorRole'] == 'ADMIN_ENTREPRISE', e)

s, r = req('POST', '/auth/login', body={'email': boss_mail, 'password': 'MauvaisMotDePasse1'})
e = entries(action='CONNEXION_ECHEC', actor=boss_mail)
check('échec de connexion journalisé (compte connu)', s == 401 and len(e) == 1 and 'incorrect' in (e[0]['detail'] or ''), (s, e))
unknown = f'inconnu.{RUN}@verif.test'
req('POST', '/auth/login', body={'email': unknown, 'password': 'x'})
e = [x for x in entries(action='CONNEXION_ECHEC') if x['detail'] == 'Compte inconnu']
check('échec sur un compte inconnu journalisé sans l’e-mail tenté', e and all(x['actorEmail'] is None for x in e), e[:2])
s, all_entries = req('GET', '/admin/audit?size=100', sa)
txt = json.dumps(all_entries, ensure_ascii=False)
check('ni mot de passe ni e-mail inconnu dans le journal', 'MauvaisMotDePasse1' not in txt and unknown not in txt and 'Secret123' not in txt)

# ---- décision du super administrateur ----
cid = req('GET', f'/admin/companies?q=Audit%20SA%20{RUN}', sa)[1]['content'][0]['id']
req('PUT', f'/admin/companies/{cid}/status', sa, {'status': 'SUSPENDUE', 'reason': 'x'})        # refusé : transition interdite
check('action refusée non journalisée', not entries(action='ENTREPRISE_DECISION', companyId=cid), entries(action='ENTREPRISE_DECISION', companyId=cid))
req('PUT', f'/admin/companies/{cid}/status', sa, {'status': 'VALIDEE'})
e = entries(action='ENTREPRISE_DECISION', companyId=cid)
check('validation journalisée avec son auteur', len(e) == 1 and e[0]['actorEmail'] == sa_mail and 'en attente → validée' in e[0]['detail'], e)

# ---- rejet et exports ----
s, job = req('POST', '/company/jobs', boss, {'title': 'Comptable', 'description': 'x', 'contractType': 'CDI', 'city': 'Cotonou',
             'country': 'Bénin', 'positionsCount': 1, 'skills': ['Excel']})
req('PUT', f'/company/jobs/{job["id"]}/status', boss, {'status': 'PUBLIEE'})
data = {'firstName': 'Kof', 'lastName': 'Audit', 'email': f'kof.{RUN}@verif.test', 'source': 'COOPTATION', 'consent': True}
app = req('POST', f'/company/jobs/{job["id"]}/applications', boss, multipart={'data': ('application/json', json.dumps(data).encode())})[1]['applicationId']
stages = req('GET', f'/company/jobs/{job["id"]}/pipeline', boss)[1]
reject = next(x for x in stages if x['kind'] == 'REJET')
req('PUT', f'/company/applications/{app}/stage', boss, {'stageId': reject['id'], 'reason': 'MOTIF SECRET', 'notifyCandidate': False})
e = entries(action='CANDIDATURE_REJET', companyId=cid)
check('rejet journalisé, sans le motif interne', len(e) == 1 and e[0]['targetId'] == app and 'MOTIF SECRET' not in (e[0]['detail'] or ''), e)

s, body = get_binary(f'/company/jobs/{job["id"]}/applications/export?format=CSV', boss)
e = entries(action='EXPORT_CANDIDATURES', companyId=cid)
check('export de candidatures journalisé (et toujours fonctionnel)', s == 200 and len(e) == 1 and 'CSV, 1 ligne' in e[0]['detail'], (s, e))
s, body = get_binary('/company/stats/export?format=XLSX', boss)
e = entries(action='EXPORT_RAPPORT', companyId=cid)
check('export de rapport journalisé', s == 200 and len(e) == 1, (s, e))

# ---- filtres et accès ----
s, r = req('GET', '/admin/audit', boss)
check('journal réservé au super administrateur (403)', s == 403, r)
s, r = req('GET', '/admin/audit?from=2026-12-01&to=2026-01-01', sa)
check('période incohérente refusée (422)', s == 422, r)

# ---- protection en base ----
rc, out, err = psql("UPDATE audit_logs SET detail = 'falsifie' WHERE id = (SELECT max(id) FROM audit_logs)")
check('modification refusée par la base', rc != 0 and 'audit ne peut pas' in err, (rc, err[:200]))
rc, out, err = psql("DELETE FROM audit_logs WHERE id = (SELECT max(id) FROM audit_logs)")
check('suppression d’une entrée récente refusée par la base', rc != 0 and '12 mois' in err, (rc, err[:200]))
rc, out, err = psql("""INSERT INTO audit_logs (occurred_at, action, detail) VALUES (NOW() - INTERVAL '13 months', 'CONNEXION', 'ancienne');
                       DELETE FROM audit_logs WHERE detail = 'ancienne'""")
check('purge d’une entrée de plus de 12 mois autorisée', rc == 0, (rc, err[:200]))

finish()
