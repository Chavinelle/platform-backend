"""Vivier de talents et isolation entre entreprises (10.6)."""
import io, json, os, re, sys, time, zipfile, urllib.request, urllib.error
from datetime import date, datetime, timedelta

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from common import *  # noqa: E402,F401,F403


sa_mail, sa_pwd = superadmin()
sa = req('POST', '/auth/login', body={'email': sa_mail, 'password': sa_pwd})[1]['accessToken']

def company(tag):
    token = register_and_login('company', 'Pat', tag, f'{tag.lower()}.{RUN}@verif.test', {'companyName': f'{tag} SA {RUN}'})
    cid = req('GET', f'/admin/companies?q={tag}%20SA%20{RUN}', sa)[1]['content'][0]['id']
    req('PUT', f'/admin/companies/{cid}/status', sa, {'status': 'VALIDEE'})
    return token

def job(token, title, publish=True):
    s, j = req('POST', '/company/jobs', token, {'title': title, 'description': 'x', 'contractType': 'CDI', 'city': 'Cotonou',
              'country': 'Bénin', 'positionsCount': 1, 'skills': ['Kotlin']})
    if publish: req('PUT', f'/company/jobs/{j["id"]}/status', token, {'status': 'PUBLIEE'})
    return j['id']

a = company('Vivier')
b = company('Autre')
cand_mail = f'sena.{RUN}@verif.test'
cand = register_and_login('candidate', 'Sena', 'Pool', cand_mail)
req('POST', '/candidate/skills', cand, {'name': f'Kotlin-{RUN}', 'level': 'AVANCE'})
j1, j2, draft = job(a, 'Dev mobile'), job(a, 'Dev backend'), job(a, 'Brouillon', publish=False)
data = {'firstName': 'Sena', 'lastName': 'Pool', 'email': cand_mail, 'source': 'COOPTATION', 'consent': True}
app1 = req('POST', f'/company/jobs/{j1}/applications', a, multipart={'data': ('application/json', json.dumps(data).encode())})[1]['applicationId']

# ---- ajout ----
s, e = req('POST', '/company/talent-pool', a, {'applicationId': app1, 'note': 'NOTE INTERNE vivier', 'tags': ['Mobile', 'mobile', 'Senior']})
check('ajout au vivier (étiquettes sans doublon de casse)', s == 200 and e['created'] and sorted(e['tags']) == ['Mobile', 'Senior'], e)
check('e-mail d’information RGPD au candidat', 'vivier de talents' in last_mail_for(cand_mail) and 'retirer' in last_mail_for(cand_mail),
      last_mail_for(cand_mail)[:200])
s, notes = req('GET', '/notifications?page=0&size=5', cand)
check('notification « vivier » pour le candidat', any(n['type'] == 'VIVIER' for n in notes['content']), notes)
s, e2 = req('POST', '/company/talent-pool', a, {'applicationId': app1, 'tags': ['Kotlin']})
check('second ajout : pas de doublon, étiquette ajoutée, note gardée', s == 200 and not e2['created'] and e2['entryId'] == e['entryId']
      and 'Kotlin' in e2['tags'] and e2['note'] == 'NOTE INTERNE vivier', e2)
entry = e['entryId']

# ---- recherche et listes ----
for label, query in (('compétence', f'skill=kotlin-{RUN}'), ('étiquette', 'tag=senior'), ('nom', 'q=sena')):
    s, r = req('GET', f'/company/talent-pool?{query}', a)
    check(f'recherche par {label}', s == 200 and any(x['entryId'] == entry for x in r['content']), r)
s, lists = req('POST', '/company/talent-lists', a, {'name': 'Profils mobiles'})
lid = lists[0]['id']
s, r = req('POST', '/company/talent-lists', a, {'name': 'profils MOBILES'})
check('nom de liste en double refusé (409)', s == 409, r)
s, r = req('PUT', f'/company/talent-lists/{lid}/members/{entry}', a)
check('ajout à une liste', s == 200 and r['lists'] == [{'id': lid, 'name': 'Profils mobiles'}], r)
s, r = req('GET', f'/company/talent-pool?listId={lid}', a)
check('filtre par liste', s == 200 and r['totalElements'] == 1, r)

# ---- isolation entre entreprises ----
s, r = req('GET', '/company/talent-pool', b)
check('une autre entreprise ne voit pas ce vivier', s == 200 and all(x['entryId'] != entry for x in r['content']), r)
s, r = req('PUT', f'/company/talent-pool/{entry}', b, {'note': 'piratage'})
check('une autre entreprise ne peut pas le modifier (404)', s == 404, r)
s, r = req('POST', '/company/talent-pool', b, {'applicationId': app1})
check('ni l’ajouter depuis une candidature qui n’est pas la sienne (404)', s == 404, r)

# ---- proposition sur une offre ----
s, r = req('POST', f'/company/talent-pool/{entry}/propose', a, {'jobId': draft})
check('proposition sur un brouillon refusée (422)', s == 422, r)
s, r = req('POST', f'/company/talent-pool/{entry}/propose', a, {'jobId': j2})
check('proposition sur une offre publiée', s == 201 and r.get('applicationId'), r)
app2 = r.get('applicationId')
s, d = req('GET', f'/company/applications/{app2}', a)
check('candidature créée avec la source « Vivier »', s == 200 and d['source'] == 'VIVIER', d.get('source') if isinstance(d, dict) else d)
check('e-mail « offre proposée » au candidat', 'Une offre vous est proposée' in last_mail_for(cand_mail), last_mail_for(cand_mail)[:200])
s, r = req('POST', f'/company/talent-pool/{entry}/propose', a, {'jobId': j2})
check('seconde proposition sur la même offre refusée (409)', s == 409, r)
s, mine = req('GET', f'/candidate/applications/{app2}', cand)
check('le candidat voit la candidature proposée', s == 200, mine)

# ---- côté candidat ----
s, pools = req('GET', '/candidate/talent-pools', cand)
check('le candidat voit l’entreprise qui le conserve', s == 200 and len(pools) == 1 and pools[0]['companyName'] == f'Vivier SA {RUN}', pools)
check('la note interne n’est jamais montrée au candidat', 'NOTE INTERNE' not in json.dumps(pools), pools)
s, r = req('DELETE', f'/candidate/talent-pools/{entry}', cand)
check('le candidat se retire du vivier', s == 204, r)
s, r = req('GET', '/company/talent-pool', a)
check('il n’apparaît plus dans le vivier de l’entreprise', all(x['entryId'] != entry for x in r['content']), r)
s, lists = req('GET', '/company/talent-lists', a)
check('ni dans la liste', next(l for l in lists if l['id'] == lid)['size'] == 0, lists)

finish()
