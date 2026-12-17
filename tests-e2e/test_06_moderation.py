"""Signalements et modération des offres (10.3)."""
import io, json, os, re, sys, time, zipfile, urllib.request, urllib.error
from datetime import date, datetime, timedelta

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from common import *  # noqa: E402,F401,F403

# signalements des exécutions précédentes : vieillis pour ne pas buter sur la limite horaire par adresse (schéma de test)
psql("UPDATE job_reports SET created_at = created_at - INTERVAL '2 hours'")


sa_mail, sa_pwd = superadmin()
sa = req('POST', '/auth/login', body={'email': sa_mail, 'password': sa_pwd})[1]['accessToken']
boss_mail = f'mod.{RUN}@verif.test'
boss = register_and_login('company', 'Moe', 'Boss', boss_mail, {'companyName': f'Mod SA {RUN}'})
cid = req('GET', f'/admin/companies?q=Mod%20SA%20{RUN}', sa)[1]['content'][0]['id']
req('PUT', f'/admin/companies/{cid}/status', sa, {'status': 'VALIDEE'})
cand = register_and_login('candidate', 'Lea', 'Cand', f'lea.{RUN}@verif.test')

def job(title):
    s, j = req('POST', '/company/jobs', boss, {'title': title, 'description': 'x', 'contractType': 'CDI', 'city': 'Cotonou',
              'country': 'Bénin', 'positionsCount': 1, 'skills': ['Vente']})
    req('PUT', f'/company/jobs/{j["id"]}/status', boss, {'status': 'PUBLIEE'})
    return j['id']

a, b, c, d, e = (job(t) for t in ('Commercial A', 'Commercial B', 'Commercial C', 'Commercial D', 'Commercial E'))

# ---- signalements ----
s, r = req('POST', f'/public/jobs/{a}/reports', body={'reason': 'FRAUDULEUSE', 'comment': 'Demande de frais d’inscription'})
check('signalement anonyme (201)', s == 201, r)
s, r = req('POST', f'/public/jobs/{a}/reports', body={'reason': 'AUTRE'})
check('doublon anonyme refusé (422)', s == 422, r)
s, r = req('POST', f'/public/jobs/{a}/reports', cand, {'reason': 'TROMPEUSE'})
check('signalement d’un candidat connecté, même adresse (201)', s == 201, r)
s, r = req('POST', f'/public/jobs/{a}/reports', body={'reason': 'NIMPORTE'})
check('motif inconnu refusé (400)', s == 400, r)
s, r = req('GET', '/admin/reports', boss)
check('modération interdite hors super administrateur (403)', s == 403, r)
s, groups = req('GET', '/admin/reports', sa)
g = next((x for x in groups if x['jobId'] == a), None)
check('signalements regroupés par offre', s == 200 and g and g['openCount'] == 2 and sum(r['reporterKnown'] for r in g['reports']) == 1, groups)

# ---- retrait ----
s, r = req('PUT', f'/admin/jobs/{a}/moderation', sa, {'action': 'RETIRER'})
check('retrait sans motif refusé (422)', s == 422, r)
s, r = req('PUT', f'/admin/jobs/{a}/moderation', sa, {'action': 'RETIRER', 'reason': 'Frais demandés aux candidats'})
check('retrait de l’offre', s == 200 and r['moderatedAt'] and r['openCount'] == 0 and all(x['status'] == 'RETENU' for x in r['reports']), r)
check('e-mail de retrait à l’entreprise', 'Frais demandés aux candidats' in last_mail_for(boss_mail), last_mail_for(boss_mail)[:200])
s, r = req('GET', f'/public/jobs/{a}')
check('offre retirée invisible au public (404)', s == 404, s)
s, r = req('GET', f'/company/jobs/{a}', boss)
check('l’entreprise voit le retrait et le motif, sans pouvoir republier',
      s == 200 and r['moderationReason'] == 'Frais demandés aux candidats' and 'PUBLIEE' not in r['allowedTransitions'], r)
req('PUT', f'/company/jobs/{a}/status', boss, {'status': 'SUSPENDUE'})
s, r = req('PUT', f'/company/jobs/{a}/status', boss, {'status': 'PUBLIEE'})
check('republication refusée (422)', s == 422, r)
s, r = req('POST', f'/company/jobs/{a}/duplicate', boss)
check('duplication d’une offre retirée refusée (422)', s == 422, r)
s, r = req('POST', f'/public/jobs/{a}/reports', body={'reason': 'AUTRE'})
check('signaler une offre retirée → 404', s == 404, r)

# ---- rétablissement ----
s, r = req('PUT', f'/admin/jobs/{a}/moderation', sa, {'action': 'RETABLIR'})
check('levée du retrait', s == 200 and r['moderatedAt'] is None, r)
s, r = req('PUT', f'/company/jobs/{a}/status', boss, {'status': 'PUBLIEE'})
check('republication possible après levée', s == 200 and r['status'] == 'PUBLIEE', r)
s, r = req('GET', f'/public/jobs/{a}')
check('de nouveau visible au public', s == 200, s)

# ---- classement et limite horaire ----
for j in (b, c, d):
    s, r = req('POST', f'/public/jobs/{j}/reports', body={'reason': 'AUTRE'})
check('3 signalements anonymes de plus (5 au total pour cette adresse)', s == 201, r)
s, r = req('POST', f'/public/jobs/{e}/reports', body={'reason': 'AUTRE'})
check('6e signalement dans l’heure refusé (422)', s == 422 and 'Trop' in json.dumps(r, ensure_ascii=False), r)
s, r = req('PUT', f'/admin/jobs/{b}/moderation', sa, {'action': 'CLASSER'})
check('classement sans suite', s == 200 and r['openCount'] == 0 and r['reports'][0]['status'] == 'CLASSE' and r['moderatedAt'] is None, r)
s, groups = req('GET', '/admin/reports', sa)
check('la liste « à traiter » ne contient plus l’offre classée', all(x['jobId'] != b for x in groups), [x['jobId'] for x in groups])
s, groups = req('GET', '/admin/reports?open=false', sa)
check('l’historique la contient', any(x['jobId'] == b for x in groups), [x['jobId'] for x in groups])

finish()
