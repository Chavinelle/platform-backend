"""Règles de gestion RG1 à RG10, vérifiées une par une par l'API (12.4 : preuve de la traçabilité).

RG3 (isolation), RG4 (validation), RG7 (notes internes) et RG8 (effacement) sont vérifiées plus en détail par
test_10, test_05, test_03 et test_12 ; ce test en reprend l'essentiel pour que chaque règle ait sa preuve ici.
"""
import os
import re
import sys
import urllib.error
import urllib.request
import uuid
from datetime import datetime, timedelta

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from common import *  # noqa: E402,F401,F403

admin, cid = validated_company('Regles')
job = published_job(admin, 'Poste règles')
cand_mail = f'rg.{RUN}@verif.test'
cand = register_and_login('candidate', 'Rita', 'Gestion', cand_mail)



def upload_cv(token):
    """Dépose un CV PDF minimal (un CV est exigé pour postuler)."""
    b = 'B' + uuid.uuid4().hex
    body = (f'--{b}\r\nContent-Disposition: form-data; name="type"\r\n\r\nCV\r\n'
            f'--{b}\r\nContent-Disposition: form-data; name="file"; filename="cv.pdf"\r\n'
            f'Content-Type: application/pdf\r\n\r\n').encode() + b'%PDF-1.4\n%%EOF\n' + f'\r\n--{b}--\r\n'.encode()
    r = urllib.request.Request(API + '/candidate/documents', data=body, method='POST', headers={
        'Authorization': 'Bearer ' + token, 'Content-Type': 'multipart/form-data; boundary=' + b})
    try:
        with urllib.request.urlopen(r) as resp:
            return resp.status
    except urllib.error.HTTPError as e:
        return e.code


check('CV déposé', upload_cv(cand) == 201)

# ---------- RG1 : une seule candidature par offre ----------
s, app = req('POST', f'/candidate/jobs/{job}/applications', cand, {'coverLetter': 'Lettre', 'consent': True, 'answers': []})
check('RG1 : première candidature acceptée', s in (200, 201), app)
app = app.get('id') if isinstance(app, dict) else None
s, r = req('POST', f'/candidate/jobs/{job}/applications', cand, {'coverLetter': 'Encore', 'consent': True, 'answers': []})
check('RG1 : seconde candidature à la même offre refusée (409)', s == 409, (s, r))

# ---------- RG2 : plus de candidature après clôture ----------
closed = published_job(admin, 'Poste clôturé')
s, r = req('PUT', f'/company/jobs/{closed}/status', admin, {'status': 'CLOTUREE'})
check('RG2 : offre clôturée', s == 200, r)
s, r = req('POST', f'/candidate/jobs/{closed}/applications', cand, {'coverLetter': 'x', 'consent': True, 'answers': []})
check('RG2 : candidature refusée sur une offre clôturée', s in (404, 422), (s, r))
s, _ = req('GET', f'/public/jobs/{closed}')
check('RG2 : offre clôturée retirée de la recherche publique', s == 404, s)

# ---------- RG3 : seuls les membres de l'entreprise voient les candidatures ----------
other, _ = validated_company('Autre')
s, _ = req('GET', f'/company/applications/{app}', other)
check('RG3 : une autre entreprise ne voit pas la candidature (404)', s == 404, s)

# ---------- RG4 : publication réservée aux entreprises validées ----------
pending = register_and_login('company', 'Paul', 'Attente', f'attente.{RUN}@verif.test', {'companyName': f'Attente SA {RUN}'})
s, j = req('POST', '/company/jobs', pending, {**JOB, 'title': 'Avant validation'})
s, r = req('PUT', f'/company/jobs/{j["id"]}/status', pending, {'status': 'PUBLIEE'}) if s in (200, 201) else (s, j)
check('RG4 : entreprise en attente : publication impossible', s in (403, 422), (s, r))

# ---------- RG5 : tout changement d'étape est historisé (auteur, date, motif) ----------
stages = req('GET', f'/company/jobs/{job}/pipeline', admin)[1]
presel = next(x for x in stages if x['name'].startswith('Présélection'))
s, r = req('PUT', f'/company/applications/{app}/stage', admin, {'stageId': presel['id'], 'reason': 'Profil cohérent',
                                                                'notifyCandidate': False, 'candidateMessage': None})
s, d = req('GET', f'/company/applications/{app}', admin)
h = d.get('history', [])[-1] if s == 200 and d.get('history') else {}
check('RG5 : changement historisé avec auteur, date et motif',
      h.get('toStageName', '').startswith('Présélection') and h.get('authorName') and h.get('date') and h.get('reason') == 'Profil cohérent', h)

# ---------- RG6 : rejet = message au candidat ; RG7 : le motif interne ne lui parvient jamais ----------
reject = next(x for x in stages if x['kind'] == 'REJET')
# (la candidature reste utile pour RG9 et RG10 : on rejette une seconde candidature)
app2 = manual_application(admin, job, 'Rémi', 'Rejet', f'rejet.{RUN}@verif.test')
s, r = req('PUT', f'/company/applications/{app2}/stage', admin, {'stageId': reject['id'], 'reason': 'MOTIF INTERNE confidentiel',
                                                                 'notifyCandidate': True, 'candidateMessage': None})
mail = last_mail_for(f'rejet.{RUN}@verif.test')
check('RG6 : le rejet envoie un message au candidat (modèle)', s == 200 and 'nous ne donnerons pas suite' in mail, mail[:300])
check('RG7 : le motif interne n\'est pas dans l\'e-mail', 'MOTIF INTERNE' not in mail, mail[:300])
req('POST', f'/company/applications/{app}/notes', admin, {'content': 'NOTE INTERNE secrète', 'mentionIds': []})
s, mine = req('GET', f'/candidate/applications/{app}', cand)
check('RG7 : ni note ni motif interne dans la vue du candidat', s == 200 and 'NOTE INTERNE' not in str(mine) and 'Profil cohérent' not in str(mine), mine)

# ---------- RG9 : pas deux entretiens sur le même créneau pour un recruteur ----------
parts = req('GET', f'/company/applications/{app}/interviews/participants', admin)[1]
admin_id = parts[0]['id']
starts = (datetime.now() + timedelta(days=4)).replace(hour=10, minute=0, second=0, microsecond=0)
body = {'type': 'VISIO', 'durationMinutes': 60, 'meetingUrl': 'https://visio.example.org/rg9', 'participantIds': [admin_id]}
s, r = req('POST', f'/company/applications/{app}/interviews', admin, {**body, 'startsAt': starts.strftime('%Y-%m-%dT%H:%M:%S')})
check('RG9 : premier entretien planifié', s in (200, 201), r)
app3 = manual_application(admin, job, 'Carl', 'Creneau', f'creneau.{RUN}@verif.test')
overlap = starts + timedelta(minutes=30)
s, r = req('POST', f'/company/applications/{app3}/interviews', admin, {**body, 'startsAt': overlap.strftime('%Y-%m-%dT%H:%M:%S')})
check('RG9 : second entretien qui chevauche le créneau du même recruteur refusé (409)', s == 409 and 'Conflit' in str(r), (s, r))
s, r = req('POST', f'/company/applications/{app3}/interviews', admin,
           {**body, 'startsAt': (starts + timedelta(hours=1)).strftime('%Y-%m-%dT%H:%M:%S')})
check('RG9 : créneau suivant (juste après) accepté', s in (200, 201), (s, r))

# ---------- RG10 : un évaluateur ne voit les notes des autres qu'après avoir soumis la sienne ----------
rec_mail = f'recruteur.{RUN}@verif.test'
req('POST', '/company/invitations', admin, {'email': rec_mail, 'role': 'RECRUTEUR'})
token = re.search(r'invitation\?token=([\w-]+)', last_mail_for(rec_mail)).group(1)
s, r = req('POST', '/auth/invitations/accept', body={'token': token, 'firstName': 'Rob', 'lastName': 'Recruteur', 'password': 'Secret123'})
s, r = req('POST', '/auth/login', body={'email': rec_mail, 'password': 'Secret123'})
rec = r.get('accessToken') if isinstance(r, dict) else None
check('RG10 : second membre de l\'équipe invité et connecté', bool(rec), r)

# ---------- notes internes : mention d'un collègue (@Prénom Nom) ----------
s, people = req('GET', f'/company/applications/{app}/notes/mentionable', admin)
rob = next((p for p in people or [] if p['name'] == 'Rob Recruteur'), None) if isinstance(people, list) else None
check('note : le collègue est proposé à la mention', rob is not None, people)
s, note = req('POST', f'/company/applications/{app}/notes', admin,
              {'content': 'À revoir ensemble, @Rob Recruteur', 'mentionIds': [rob['id']] if rob else []})
check('note avec mention enregistrée', s in (200, 201) and [m['name'] for m in note.get('mentions', [])] == ['Rob Recruteur'], (s, note))
s, page = req('GET', '/notifications', rec)
items = page.get('content', []) if isinstance(page, dict) else []
mention = next((n for n in items if n['type'] == 'MENTION'), None)
check('le collègue mentionné est notifié, lien vers l\'onglet « Notes »',
      mention is not None and mention['link'] == f'/recruteur/candidatures/{app}?onglet=notes', items[:2])
check('le texte de la note ne sort pas dans la notification (RG7)', mention is None or 'revoir' not in (mention.get('body') or ''), mention)


def submit(token, ev, notes, opinion):
    scores = [{'scoreId': x['id'], 'score': n, 'comment': None} for x, n in zip(ev['scores'], notes)]
    return req('POST', f'/company/applications/{app}/evaluations/{ev["id"]}/submit', token,
               {'version': ev['version'], 'opinion': opinion, 'comment': 'Avis', 'scores': scores})


s, ev_admin = req('POST', f'/company/applications/{app}/evaluations', admin, {'templateId': None, 'interviewId': None})
s, r = submit(admin, ev_admin, [5, 5, 4, 4], 'TRES_FAVORABLE')
check('RG10 : première évaluation soumise', s == 200, r)
s, ev_rec = req('POST', f'/company/applications/{app}/evaluations', rec, {'templateId': None, 'interviewId': None})
s, lst = req('GET', f'/company/applications/{app}/evaluations', rec)
check('RG10 : brouillon en cours : évaluations des autres et score global masqués',
      s == 200 and lst['othersVisible'] is False and lst['others'] == [] and lst.get('globalScore') is None, lst)
s, r = submit(rec, ev_rec, [3, 3, 3, 3], 'FAVORABLE')
s, lst = req('GET', f'/company/applications/{app}/evaluations', rec)
check('RG10 : après soumission : évaluation de l\'autre visible',
      s == 200 and lst['othersVisible'] is True and len(lst['others']) == 1, lst)


# ---------- Pipeline : on avance d'une étape, on recule d'une étape (motif), on rejette, on rouvre ----------
line = sorted((x for x in stages if x['kind'] != 'REJET'), key=lambda x: x['sortOrder'])
appP = manual_application(admin, job, 'Pia', 'Pipeline', f'pipeline.{RUN}@verif.test')
move = lambda st, reason=None: req('PUT', f'/company/applications/{appP}/stage', admin,
                                   {'stageId': st['id'], 'reason': reason, 'notifyCandidate': False, 'candidateMessage': None})
s, r = move(line[3])
check('pipeline : sauter des étapes refusé (422)', s == 422 and 'une étape à la fois' in str(r), (s, r))
s, r = move(hire_stage := next(x for x in stages if x['kind'] == 'EMBAUCHE'))
check("pipeline : embaucher depuis l'entrée refusé (422)", s == 422 and 'Proposition' in str(r), (s, r))
s, r = move(line[1])
check('pipeline : étape suivante acceptée', s == 200 and r.get('stageName') == line[1]['name'], (s, r))
s, r = move(line[0])
check('pipeline : retour en arrière sans motif refusé (422)', s == 422 and 'précédente' in str(r), (s, r))
s, r = move(line[0], 'Erreur de manipulation')
check("pipeline : retour d'une étape avec motif accepté", s == 200 and r.get('stageName') == line[0]['name'], (s, r))
move(line[1])
s, r = move(reject, 'Profil finalement écarté')
check('pipeline : rejet depuis une étape active', s == 200 and r.get('status') == 'REJETEE', (s, r))
s, r = move(line[2])
check('pipeline : une candidature rejetée ne se déplace pas (422)', s == 422 and 'Rouvrir' in str(r), (s, r))
s, r = req('POST', f'/company/applications/{appP}/reopen', admin, {'reason': ''})
check('pipeline : réouverture sans motif refusée (400)', s == 400, (s, r))
s, r = req('POST', f'/company/applications/{appP}/reopen', admin, {'reason': 'Le poste a évolué'})
check("pipeline : réouverture → retour à l'étape d'avant le rejet", s == 200 and r.get('stageName') == line[1]['name']
      and r.get('status') == 'EN_COURS', (s, r))
for st in line[2:-1]:
    move(st)
s, r = move(hire_stage)
check('pipeline : embauche depuis « Proposition » acceptée', s == 200 and r.get('status') == 'EMBAUCHEE', (s, r))
s, r = move(reject, 'test')
check('pipeline : embauche définitive (rejet refusé, 422)', s == 422 and 'définitive' in str(r), (s, r))
s, r = req('POST', f'/company/applications/{appP}/reopen', admin, {'reason': 'test'})
check('pipeline : une embauche ne se rouvre pas (422)', s == 422, (s, r))

# ---------- RG8 : effacement à la demande ----------
s, _ = req('POST', '/candidate/account/erase', cand, {'password': 'Secret123', 'confirmation': 'SUPPRIMER'})
s2, d = req('GET', f'/company/applications/{app}', admin)
check('RG8 : à sa demande, le candidat est anonymisé (« Candidat supprimé »)',
      s == 204 and s2 == 200 and d['candidate']['lastName'] == 'supprimé' and cand_mail not in str(d), (s, d.get('candidate')))

# ---------- manager non assigné : la liste des offres ne lui propose pas les candidatures ----------
mgr_mail = f'manager.{RUN}@verif.test'
req('POST', '/company/invitations', admin, {'email': mgr_mail, 'role': 'MANAGER'})
token = re.search(r'invitation\?token=([\w-]+)', last_mail_for(mgr_mail)).group(1)
req('POST', '/auth/invitations/accept', body={'token': token, 'firstName': 'Mia', 'lastName': 'Manager', 'password': 'Secret123'})
s, r = req('POST', '/auth/login', body={'email': mgr_mail, 'password': 'Secret123'})
mgr = r.get('accessToken') if isinstance(r, dict) else None
s, lst = req('GET', '/company/jobs?size=50', mgr)
row = next((j for j in (lst or {}).get('content', []) if j['id'] == job), None) if isinstance(lst, dict) else None
s2, _ = req('GET', f'/company/jobs/{job}/applications?page=0&size=1', mgr)
check('manager non assigné : offre listée sans accès aux candidatures (applicationsVisible = false, 403)',
      row is not None and row.get('applicationsVisible') is False and s2 == 403, (row, s2))
s, lst = req('GET', '/company/jobs?size=50', admin)
row = next((j for j in (lst or {}).get('content', []) if j['id'] == job), None) if isinstance(lst, dict) else None
check('RH : applicationsVisible = true sur la même offre', row is not None and row.get('applicationsVisible') is True, row)

finish()
