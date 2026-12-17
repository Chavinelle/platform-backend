"""Tableau de bord du candidat (9.5), dont RG7."""
import io, json, os, re, sys, time, zipfile, urllib.request, urllib.error
from datetime import date, datetime, timedelta

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from common import *  # noqa: E402,F401,F403


admin = register_and_login('company', 'Rita', 'Rh', f'rh.{RUN}@verif.test', {'companyName': f'Dash SA {RUN}'})
psql(f"UPDATE companies SET status='VALIDEE' WHERE name='Dash SA {RUN}'")
cmail = f'yao.{RUN}@verif.test'
cand = register_and_login('candidate', 'Yao', 'Agbo', cmail)

s, r = req('GET', '/candidate/dashboard', cand)
check('tableau de bord vide', s == 200 and r['counts']['total'] == 0 and r['recentActivity'] == [], r)

s, job = req('POST', '/company/jobs', admin, {'title': 'Chef de projet', 'description': 'x', 'contractType': 'CDI',
             'city': 'Cotonou', 'country': 'Bénin', 'positionsCount': 1, 'skills': ['Gestion']})
req('PUT', f'/company/jobs/{job["id"]}/status', admin, {'status': 'PUBLIEE'})
data = {'firstName': 'Yao', 'lastName': 'Agbo', 'email': cmail, 'source': 'COOPTATION', 'consent': True,
        'comment': 'NOTE INTERNE SECRETE'}
s, r = req('POST', f'/company/jobs/{job["id"]}/applications', admin, multipart={'data': ('application/json', json.dumps(data).encode())})
app = r['applicationId']
s, parts = req('GET', f'/company/applications/{app}/interviews/participants', admin)
starts = (datetime.now() + timedelta(days=5)).replace(hour=11, minute=0, second=0, microsecond=0)
req('POST', f'/company/applications/{app}/interviews', admin, {'type': 'VISIO', 'startsAt': starts.strftime('%Y-%m-%dT%H:%M:%S'),
    'durationMinutes': 30, 'meetingUrl': 'https://visio.example.org/x', 'participantIds': [parts[0]['id']]})
s, q = req('POST', '/company/test-questions', admin, {'type': 'TEXTE', 'statement': 'Pourquoi nous ?', 'points': 2, 'options': []})
s, test = req('POST', '/company/tests', admin, {'title': 'Motivation', 'durationMinutes': 15, 'questionIds': [q['id']]})
req('POST', f'/company/applications/{app}/tests', admin, {'testId': test['id'], 'deadlineDays': 3})
req('POST', f'/company/applications/{app}/messages', admin, {'body': 'Bonjour Yao'})
req('POST', f'/company/applications/{app}/messages', admin, {'body': 'Avez-vous reçu le test ?'})
s, stages = req('GET', f'/company/jobs/{job["id"]}/pipeline', admin)
std = next(x for x in stages if x['kind'] == 'STANDARD')
req('PUT', f'/company/applications/{app}/stage', admin, {'stageId': std['id'], 'reason': 'MOTIF INTERNE'})

s, d = req('GET', '/candidate/dashboard', cand)
check('compteurs : 1 candidature en cours', s == 200 and d['counts'] == {'total': 1, 'active': 1, 'hired': 0, 'notRetained': 0, 'withdrawn': 0}, d)
check('1 entretien à venir, réponse attendue', len(d['upcomingInterviews']) == 1 and d['upcomingInterviews'][0]['needsAnswer'], d['upcomingInterviews'])
check('1 test à passer (Motivation)', len(d['pendingTests']) == 1 and d['pendingTests'][0]['testTitle'] == 'Motivation', d['pendingTests'])
check('2 messages non lus', d['unreadMessages'] == 2 and d['unreadThreads'][0]['count'] == 2, d)
labels = [a['label'] for a in d['recentActivity']]
check('dernières évolutions (étape, dépôt)', any('Passage à l' in l for l in labels) and 'Candidature déposée' in labels, labels)
txt = json.dumps(d, ensure_ascii=False)
check('RG7 : aucune note ni motif interne', 'SECRETE' not in txt and 'MOTIF INTERNE' not in txt, txt[:300])
check('complétude du profil présente', isinstance(d['profileCompletion'], int), d['profileCompletion'])

req('GET', f'/candidate/applications/{app}/messages', cand)       # ouvrir le fil
s, d = req('GET', '/candidate/dashboard', cand)
check('messages lus après ouverture du fil', d['unreadMessages'] == 0, d)
s, r = req('GET', '/candidate/dashboard', admin)
check('un recruteur n’a pas accès (403)', s == 403, r)

finish()
