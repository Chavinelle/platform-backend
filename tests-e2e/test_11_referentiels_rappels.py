"""Référentiels (10.4) et rappels d'entretien planifiés (lent : jusqu'à 5 min)."""
import io, json, os, re, sys, time, zipfile, urllib.request, urllib.error
from datetime import date, datetime, timedelta

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from common import *  # noqa: E402,F401,F403


sa_mail, sa_pwd = superadmin()
sa = req('POST', '/auth/login', body={'email': sa_mail, 'password': sa_pwd})[1]['accessToken']
boss = register_and_login('company', 'Rex', 'Ref', f'ref.{RUN}@verif.test', {'companyName': f'Ref SA {RUN}'})
cid = req('GET', f'/admin/companies?q=Ref%20SA%20{RUN}', sa)[1]['content'][0]['id']
req('PUT', f'/admin/companies/{cid}/status', sa, {'status': 'VALIDEE'})
ca = register_and_login('candidate', 'Ana', 'Ref', f'ana.{RUN}@verif.test')
cb = register_and_login('candidate', 'Ben', 'Ref', f'ben.{RUN}@verif.test')

skill = f'zigzag-{RUN}'
s, r = req('POST', '/candidate/skills', ca, {'name': skill, 'level': 'AVANCE'})
check('compétence du candidat A', s == 201, r)
# doublon de casse sur le même profil (impossible par l'API, possible dans des données anciennes)
rc, out, err = psql(f"""INSERT INTO skills (profile_id, name, level)
    SELECT profile_id, '{skill.upper()}', 'DEBUTANT' FROM skills WHERE name = '{skill}'""")
check('doublon de casse inséré (SQL, schéma de test)', rc == 0, err)
req('POST', '/candidate/skills', cb, {'name': f'  {skill.capitalize()} ', 'level': 'EXPERT'})
s, job = req('POST', '/company/jobs', boss, {'title': 'Ingénieur', 'description': 'x', 'contractType': 'CDI',
             'city': f'porto-{RUN}', 'country': 'Portugal', 'positionsCount': 1, 'skills': [skill, 'Python']})
s, job2 = req('POST', '/company/jobs', boss, {'title': 'Ingénieur 2', 'description': 'x', 'contractType': 'CDI',
              'city': f'  PORTO-{RUN}', 'country': 'Portugal', 'positionsCount': 1, 'skills': ['Python']})

# ---- valeurs libres ----
s, r = req('GET', '/admin/referentials/COMPETENCE', boss)
check('gestion des référentiels interdite hors super administrateur (403)', s == 403, r)
s, v = req('GET', '/admin/referentials/COMPETENCE', sa)
fv = next((f for f in v['freeValues'] if f['value'].lower() == skill), None)
check('valeur libre repérée : 4 utilisations, 3 orthographes', fv and fv['count'] == 4 and fv['variants'] == 3, v['freeValues'][:5])

# ---- ajout au référentiel : les orthographes sont harmonisées, sans doublon ----
label = f'ZigZag-{RUN}'
s, v = req('POST', '/admin/referentials/COMPETENCE', sa, {'label': label})
item = next((i for i in v['items'] if i['label'] == label), None)
check('ajout au référentiel (3 utilisations après dédoublonnage)', s == 200 and item and item['usage'] == 3, item)
check('la valeur ne figure plus parmi les valeurs libres', all(f['value'].lower() != skill for f in v['freeValues']), v['freeValues'][:5])
s, skills_a = req('GET', '/candidate/skills', ca)
check('candidat A : une seule compétence, au bon libellé', [x['name'] for x in skills_a] == [label], skills_a)
s, skills_b = req('GET', '/candidate/skills', cb)
check('candidat B : libellé harmonisé', [x['name'] for x in skills_b] == [label], skills_b)
s, j = req('GET', f'/company/jobs/{job["id"]}', boss)
check('compétence de l’offre harmonisée', sorted(j['skills']) == sorted([label, 'Python']), j['skills'])
s, r = req('POST', '/admin/referentials/COMPETENCE', sa, {'label': label.lower()})
check('doublon de casse dans le référentiel refusé (409)', s == 409, r)
s, sug = req('GET', '/public/referentials/COMPETENCE')
check('suggestions publiques (sans connexion)', s == 200 and label in sug, sug[:10])

# ---- renommage ----
renamed = f'Zigzag Pro {RUN}'
s, v = req('PUT', f'/admin/referentials/COMPETENCE/{item["id"]}', sa, {'label': renamed})
check('renommage', s == 200 and any(i['label'] == renamed and i['usage'] == 3 for i in v['items']), v['items'][:5])
s, skills_a = req('GET', '/candidate/skills', ca)
check('les données suivent le renommage', [x['name'] for x in skills_a] == [renamed], skills_a)

# ---- archivage ----
req('POST', f'/admin/referentials/COMPETENCE/{item["id"]}/archive', sa)
check('entrée archivée retirée des suggestions', renamed not in req('GET', '/public/referentials/COMPETENCE')[1])
s, skills_a = req('GET', '/candidate/skills', ca)
check('archiver ne touche pas aux données', [x['name'] for x in skills_a] == [renamed], skills_a)
req('POST', f'/admin/referentials/COMPETENCE/{item["id"]}/restore', sa)

# ---- fusion de villes ----
s, v = req('POST', '/admin/referentials/VILLE', sa, {'label': f'Lisbonne-{RUN}'})
target = next(i for i in v['items'] if i['label'] == f'Lisbonne-{RUN}')
s, v = req('POST', '/admin/referentials/VILLE/merge', sa, {'value': f'porto-{RUN}', 'targetId': target['id']})
t2 = next(i for i in v['items'] if i['id'] == target['id'])
check('fusion : les 2 offres « porto » passent à Lisbonne', s == 200 and t2['usage'] == 2, t2)
s, j2 = req('GET', f'/company/jobs/{job2["id"]}', boss)
check('ville de l’offre fusionnée', j2['city'] == f'Lisbonne-{RUN}', j2['city'])
s, r = req('GET', '/admin/referentials/INCONNU', sa)
check('référentiel inconnu refusé (400)', s == 400, s)

# ---- rappels d'entretien (correction : JPQL au lieu de SQL natif sans schéma) ----
req('PUT', f'/company/jobs/{job["id"]}/status', boss, {'status': 'PUBLIEE'})
data = {'firstName': 'Ana', 'lastName': 'Ref', 'email': f'ana.{RUN}@verif.test', 'source': 'COOPTATION', 'consent': True}
s, r = req('POST', f'/company/jobs/{job["id"]}/applications', boss, multipart={'data': ('application/json', json.dumps(data).encode())})
app = r['applicationId']
parts = req('GET', f'/company/applications/{app}/interviews/participants', boss)[1]
starts = (datetime.now() + timedelta(hours=3)).replace(second=0, microsecond=0)
s, itv = req('POST', f'/company/applications/{app}/interviews', boss, {'type': 'TELEPHONE',
             'startsAt': starts.strftime('%Y-%m-%dT%H:%M:%S'), 'durationMinutes': 30, 'location': '+229 01',
             'participantIds': [parts[0]['id']]})
check('entretien dans 3 h (rappel 1 h encore en attente)', s in (200, 201) and itv.get('id'), itv)
# on rapproche l'entretien à 50 min : le rappel « 1 h avant » devient dû (le 24 h est déjà marqué, l'invitation venant de partir)
soon = (datetime.now() + timedelta(minutes=50)).replace(microsecond=0)
rc, out, err = psql(f"""UPDATE interviews SET starts_at = '{soon:%Y-%m-%d %H:%M:%S}',
    ends_at = '{soon + timedelta(minutes=30):%Y-%m-%d %H:%M:%S}' WHERE id = {itv['id']} AND reminder_1h_sent_at IS NULL""")
check('entretien rapproché à 50 min (SQL, schéma de test)', rc == 0 and out == 'UPDATE 1', (out, err))
print('… attente du passage de la tâche des rappels (toutes les 5 minutes)')
deadline = time.time() + 330
found = False
while time.time() < deadline and not found:
    found = 'Rappel : entretien le' in last_mail_for(f'ana.{RUN}@verif.test')
    time.sleep(5)
check('rappel « 1 h avant » envoyé au candidat par la tâche planifiée', found, last_mail_for(f'ana.{RUN}@verif.test')[:200])
check('aucune erreur de la tâche des rappels', "Échec de l'envoi des rappels" not in log_text())
rc, out, err = psql(f"SELECT reminder_1h_sent_at IS NOT NULL FROM interviews WHERE id = {itv['id']}")
check('rappel réservé en base (pas de double envoi)', out == 't', (out, err))

finish()
