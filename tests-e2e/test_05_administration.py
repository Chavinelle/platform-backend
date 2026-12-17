"""Super administrateur : entreprises et comptes (10.1, 10.2)."""
import io, json, os, re, sys, time, zipfile, urllib.request, urllib.error
from datetime import date, datetime, timedelta

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from common import *  # noqa: E402,F401,F403


sa_mail, sa_pwd = superadmin()   # split() retire aussi 

s, r = req('POST', '/auth/login', body={'email': sa_mail, 'password': sa_pwd})
check('connexion du super administrateur créé au démarrage', s == 200 and r.get('accessToken'), r)
sa = r.get('accessToken')
s, me = req('GET', '/me', sa)
sa_id = me.get('id')

# ---- entreprise en attente ----
admin_mail = f'boss.{RUN}@verif.test'
boss = register_and_login('company', 'Ada', 'Boss', admin_mail, {'companyName': f'Admin SA {RUN}'})
s, r = req('GET', '/admin/companies', boss)
check('un administrateur d’entreprise n’a pas accès à /admin (403)', s == 403, r)
s, lst = req('GET', f'/admin/companies?status=EN_ATTENTE&q=admin%20sa%20{RUN}', sa)
check('entreprise en attente trouvée (recherche + filtre)', s == 200 and lst['totalElements'] == 1 and lst['content'][0]['adminEmail'] == admin_mail, lst)
cid = lst['content'][0]['id']
s, job = req('POST', '/company/jobs', boss, {'title': 'Testeur', 'description': 'x', 'contractType': 'CDI', 'city': 'Cotonou',
             'country': 'Bénin', 'positionsCount': 1, 'skills': ['QA']})
s, r = req('PUT', f'/company/jobs/{job["id"]}/status', boss, {'status': 'PUBLIEE'})
check('publication impossible tant que l’entreprise est en attente', s != 200 or r.get('status') != 'PUBLIEE', r)

s, r = req('PUT', f'/admin/companies/{cid}/status', sa, {'status': 'SUSPENDUE', 'reason': 'x'})
check('transition interdite (en attente → suspendue) refusée (422)', s == 422, r)
s, r = req('PUT', f'/admin/companies/{cid}/status', sa, {'status': 'VALIDEE'})
check('validation de l’entreprise', s == 200 and r['company']['status'] == 'VALIDEE' and len(r['members']) == 1, r)
check('e-mail de validation à l’administrateur', 'Votre entreprise est validée' in last_mail_for(admin_mail), last_mail_for(admin_mail)[:200])
s, r = req('PUT', f'/company/jobs/{job["id"]}/status', boss, {'status': 'PUBLIEE'})
check('publication possible après validation (sans SQL)', s == 200 and r.get('status') == 'PUBLIEE', r)

# ---- suspension ----
s, r = req('PUT', f'/admin/companies/{cid}/status', sa, {'status': 'SUSPENDUE', 'reason': '  '})
check('suspension sans motif refusée (422)', s == 422, r)
s, r = req('PUT', f'/admin/companies/{cid}/status', sa, {'status': 'SUSPENDUE', 'reason': 'Offres non conformes'})
check('suspension avec motif', s == 200 and r['company']['statusReason'] == 'Offres non conformes', r)
check('e-mail de suspension avec le motif', 'Offres non conformes' in last_mail_for(admin_mail), last_mail_for(admin_mail)[:300])
s, r = req('GET', '/company/jobs?page=0&size=5', boss)
check('session en cours refusée après suspension (401/403)', s in (401, 403), (s, r))
s, r = req('POST', '/auth/login', body={'email': admin_mail, 'password': 'Secret123'})
check('connexion refusée avec un message clair', s in (401, 403) and 'suspendue' in json.dumps(r, ensure_ascii=False), r)
s, r = req('GET', f'/public/jobs/{job["id"]}')
check('offre d’une entreprise suspendue invisible au public', s == 404, (s, r))
s, r = req('PUT', f'/admin/companies/{cid}/status', sa, {'status': 'VALIDEE'})
check('levée de la suspension', s == 200 and r['company']['status'] == 'VALIDEE' and r['company']['statusReason'] is None, r)
s, r = req('POST', '/auth/login', body={'email': admin_mail, 'password': 'Secret123'})
check('connexion de nouveau possible', s == 200, r)
boss = r.get('accessToken')

# ---- comptes ----
cand_mail = f'cand.{RUN}@verif.test'
cand = register_and_login('candidate', 'Kemi', 'Cand', cand_mail)
s, lst = req('GET', f'/admin/users?role=CANDIDAT&q={cand_mail}', sa)
check('recherche de compte (rôle + e-mail)', s == 200 and lst['totalElements'] == 1, lst)
uid = lst['content'][0]['id']
s, r = req('PUT', f'/admin/users/{uid}/status', sa, {'status': 'SUSPENDU', 'reason': 'Spam'})
check('suspension du candidat', s == 200 and r['status'] == 'SUSPENDU', r)
s, r = req('GET', '/candidate/dashboard', cand)
check('session du candidat suspendu refusée', s in (401, 403), (s, r))
s, r = req('PUT', f'/admin/users/{uid}/status', sa, {'status': 'ACTIF'})
check('réactivation', s == 200 and r['status'] == 'ACTIF', r)
s, r = req('POST', '/auth/login', body={'email': cand_mail, 'password': 'Secret123'})
check('connexion après réactivation', s == 200, r)

s, r = req('PUT', f'/admin/users/{sa_id}/status', sa, {'status': 'SUSPENDU'})
check('impossible de suspendre son propre compte (403)', s == 403, r)
s, lst = req('GET', f'/admin/users?q={admin_mail}', sa)
boss_id = lst['content'][0]['id']
s, r = req('PUT', f'/admin/users/{boss_id}/status', sa, {'status': 'DESACTIVE'})
check('dernier administrateur actif d’une entreprise protégé (422)', s == 422, r)

finish()
