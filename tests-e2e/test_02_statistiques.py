"""Indicateurs de recrutement (9.1, 9.2) sur des données aux chiffres connus."""
import io, json, os, re, sys, time, zipfile, urllib.request, urllib.error
from datetime import date, datetime, timedelta

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from common import *  # noqa: E402,F401,F403


admin_mail = f'stats.{RUN}@verif.test'
admin = register_and_login('company', 'Sam', 'Stats', admin_mail, {'companyName': f'Stats SA {RUN}'})
psql(f"UPDATE companies SET status='VALIDEE' WHERE name='Stats SA {RUN}'")

def make_job(title):
    s, job = req('POST', '/company/jobs', admin, {'title': title, 'description': 'Poste de test', 'contractType': 'CDI',
                 'city': 'Cotonou', 'country': 'Bénin', 'positionsCount': 1, 'skills': ['Excel']})
    s2, r = req('PUT', f'/company/jobs/{job["id"]}/status', admin, {'status': 'PUBLIEE'})
    check(f'publication {title}', s2 == 200 and r.get('status') == 'PUBLIEE', r)
    return job['id']

job_a = make_job('Data analyst')
job_b = make_job('Comptable')
s, stages = req('GET', f'/company/jobs/{job_a}/pipeline', admin)
standard = next(x for x in stages if x['kind'] == 'STANDARD')
hire = next(x for x in stages if x['kind'] == 'EMBAUCHE')
reject = next(x for x in stages if x['kind'] == 'REJET')

def manual(job, first, source='COOPTATION'):
    data = {'firstName': first, 'lastName': 'Test', 'email': f'{first.lower()}.{RUN}@verif.test', 'source': source, 'consent': True}
    s, r = req('POST', f'/company/jobs/{job}/applications', admin, multipart={'data': ('application/json', json.dumps(data).encode())})
    check(f'ajout manuel {first}', s in (200, 201), r)
    return r['applicationId']

a1 = manual(job_a, 'Ama')                 # → en cours → embauchée
a2 = manual(job_a, 'Bio', 'RESEAUX_SOCIAUX')  # → en cours (entretien)
a3 = manual(job_a, 'Ceda')                # → rejetée depuis l'entrée
a4 = manual(job_b, 'Dodji', 'MANUEL')     # reste reçue
# règle du pipeline : on avance d'une étape à la fois jusqu'à « Embauché »
line = sorted((x for x in stages if x['kind'] != 'REJET'), key=lambda x: x['sortOrder'])
for step in line[1:-1]:
    req('PUT', f'/company/applications/{a1}/stage', admin, {'stageId': step['id']})
s, r = req('PUT', f'/company/applications/{a1}/stage', admin, {'stageId': hire['id']})
check('embauche de a1', s == 200 and r['status'] == 'EMBAUCHEE', r)
req('PUT', f'/company/applications/{a2}/stage', admin, {'stageId': standard['id']})
s, parts = req('GET', f'/company/applications/{a2}/interviews/participants', admin)
starts = (datetime.now() + timedelta(days=2)).replace(hour=9, minute=0, second=0, microsecond=0)
s, r = req('POST', f'/company/applications/{a2}/interviews', admin, {'type': 'TELEPHONE', 'startsAt': starts.strftime('%Y-%m-%dT%H:%M:%S'),
           'durationMinutes': 30, 'location': '+229 00 00 00', 'participantIds': [parts[0]['id']]})
check('entretien de a2', s in (200, 201) and r.get('id') is not None, r)
s, r = req('PUT', f'/company/applications/{a3}/stage', admin, {'stageId': reject['id'], 'reason': 'x', 'notifyCandidate': False})
check('rejet de a3', s == 200, r)

# ---- toute l'entreprise ----
s, st = req('GET', '/company/stats', admin)
check('statistiques (90 jours par défaut, par semaine)', s == 200 and st['period']['granularity'] == 'WEEK', st if s != 200 else st['period'])
t = st['totals']
check('totaux : 4 reçues, 2 en cours/reçues, 1 embauchée, 1 rejetée, 2 offres publiées',
      (t['applications'], t['inProgress'], t['hired'], t['rejected'], t['publishedJobs']) == (4, 2, 1, 1, 2), t)
check('somme de la chronologie = 4', sum(b['applications'] for b in st['timeline']) == 4, st['timeline'])
check('par source (COOPTATION en tête : 2)', st['bySource'][0] == {'source': 'COOPTATION', 'count': 2}, st['bySource'])
check('par offre (Data analyst : 3 dont 1 embauche)', st['byJob'][0] == {'jobId': job_a, 'title': 'Data analyst', 'applications': 3, 'hired': 1}, st['byJob'])
conv = {c['key']: c for c in st['conversion']}
check('entonnoir cumulatif : 4 → 2 examinées → 2 en entretien (dont l’embauchée) → 1 embauchée',
      [conv[k]['count'] for k in ('RECUES', 'EXAMINEES', 'ENTRETIEN', 'EMBAUCHEES')] == [4, 2, 2, 1], st['conversion'])
check('aucun taux de passage au-delà de 100 %', all(c['fromPrevious'] is None or float(c['fromPrevious']) <= 100 for c in st['conversion']), st['conversion'])
check('passages : entretien 100 % des examinées, embauche 50 %', float(conv['ENTRETIEN']['fromPrevious']) == 100.0
      and float(conv['EMBAUCHEES']['fromPrevious']) == 50.0, st['conversion'])
check('taux : examinées 50 %, embauchées 25 %', float(conv['EXAMINEES']['rate']) == 50.0 and float(conv['EMBAUCHEES']['rate']) == 25.0, st['conversion'])
tth = st['timeToHire']
check('délai d’embauche : 1 embauche, 0 jour', tth['hires'] == 1 and float(tth['averageDays']) == 0.0 and tth['minDays'] == 0, tth)
check('sans offre choisie : pas de détail par étape', st['byStage'] == [], st['byStage'])

# ---- une offre ----
s, st = req('GET', f'/company/stats?jobId={job_a}', admin)
entry = next(x for x in st['byStage'] if x['kind'] == 'ENTREE')
std = next(x for x in st['byStage'] if x['stageId'] == standard['id'])
hired_stage = next(x for x in st['byStage'] if x['stageId'] == hire['id'])
check('par étape : entrée atteinte par 3', entry['reached'] == 3, st['byStage'])
check('par étape : étape standard atteinte par 2, 1 actuellement', std['reached'] == 2 and std['current'] == 1, std)
check('par étape : embauche 1', hired_stage['current'] == 1 and hired_stage['reached'] == 1, hired_stage)
check('titre de l’offre dans la période', st['period']['jobTitle'] == 'Data analyst', st['period'])

# ---- période et erreurs ----
today = date.today()
s, st = req('GET', f'/company/stats?from={(today - timedelta(days=6)).isoformat()}&to={today.isoformat()}', admin)
check('7 jours → 7 tranches journalières', s == 200 and st['period']['granularity'] == 'DAY' and len(st['timeline']) == 7, st.get('period') if isinstance(st, dict) else st)
s, r = req('GET', f'/company/stats?from={today.isoformat()}&to={(today - timedelta(days=1)).isoformat()}', admin)
check('début après la fin refusé (422)', s == 422, r)
s, r = req('GET', f'/company/stats?from={(today - timedelta(days=400)).isoformat()}&to={today.isoformat()}', admin)
check('période de plus de 366 jours refusée (422)', s == 422, r)
s, r = req('GET', '/company/stats?jobId=999999', admin)
check('offre inconnue → 404', s == 404, r)
s, r = req('GET', f'/company/stats?from={(today - timedelta(days=3650)).isoformat()}&to={(today - timedelta(days=3400)).isoformat()}', admin)
check('période sans données → zéros, pas d’erreur', s == 200 and r['totals']['applications'] == 0 and r['timeToHire']['averageDays'] is None, r)

finish()
