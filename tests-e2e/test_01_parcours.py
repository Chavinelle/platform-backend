"""Parcours complet : inscription, offre, candidatures, entretien, messagerie, évaluation, test en ligne, comparaison, modèles d'e-mails, rejet, préférences."""
import io, json, os, re, sys, time, zipfile, urllib.request, urllib.error
from datetime import date, datetime, timedelta

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from common import *  # noqa: E402,F401,F403

# ======================= Comptes =======================
admin_mail = f'admin.{RUN}@verif.test'
cand_mail = f'awa.{RUN}@verif.test'
admin = register_and_login('company', 'Paul', 'Admin', admin_mail,
                           {'companyName': f'Verif SA {RUN}', 'sector': 'IT', 'country': 'Bénin'})
rc, out, err = psql(f"UPDATE companies SET status='VALIDEE' WHERE name='Verif SA {RUN}'")
check('validation de l’entreprise (SQL, schéma de test)', rc == 0, err)
cand = register_and_login('candidate', 'Awa', 'Kouassi', cand_mail)
if not (admin and cand):
    sys.exit(1)
s, me = req('GET', '/users/me', admin)
admin_id = me.get('id') if isinstance(me, dict) else None

# ======================= Offre =======================
s, job = req('POST', '/company/jobs', admin, {
    'title': 'Développeur Java', 'description': 'Poste de test', 'contractType': 'CDI', 'city': 'Cotonou',
    'country': 'Bénin', 'positionsCount': 1, 'skills': ['Java']})
check('création d’offre', s in (200, 201), job)
job_id = job['id']
s, r = req('PUT', f'/company/jobs/{job_id}/status', admin, {'status': 'PUBLIEE'})
check('publication de l’offre', s == 200 and r.get('status') == 'PUBLIEE', r)
s, stages = req('GET', f'/company/jobs/{job_id}/pipeline', admin)
check('pipeline de l’offre', s == 200 and len(stages) >= 3, stages)

# ======================= Candidatures (ajout manuel) =======================
def manual(first, last, email):
    data = {'firstName': first, 'lastName': last, 'email': email, 'source': 'COOPTATION', 'consent': True}
    s, r = req('POST', f'/company/jobs/{job_id}/applications', admin,
               multipart={'data': ('application/json', json.dumps(data).encode())})
    check(f'ajout manuel {email}', s in (200, 201), r)
    return r.get('applicationId') if isinstance(r, dict) else None

app1 = manual('Awa', 'Kouassi', cand_mail)
app2 = manual('Koffi', 'Mensah', f'koffi.{RUN}@verif.test')

s, lst = req('GET', f'/company/jobs/{job_id}/applications?page=0&size=20', admin)
check('liste des candidatures (avec score)', s == 200 and all('scoreHidden' in a for a in lst['content']), lst)

s, mine = req('GET', f'/candidate/applications/{app1}', cand)
check('le candidat voit sa candidature', s == 200, mine)

# ======================= Entretien =======================
s, parts = req('GET', f'/company/applications/{app1}/interviews/participants', admin)
check('participants possibles (soi-même compris)', s == 200 and len(parts) >= 1, parts)
admin_id = parts[0]['id'] if s == 200 and parts else admin_id
starts = (datetime.now() + timedelta(days=3)).replace(hour=10, minute=0, second=0, microsecond=0)
s, itv = req('POST', f'/company/applications/{app1}/interviews', admin, {
    'type': 'VISIO', 'startsAt': starts.strftime('%Y-%m-%dT%H:%M:%S'), 'durationMinutes': 45,
    'meetingUrl': 'https://visio.example.org/abc', 'participantIds': [admin_id]})
check('planification d’entretien', s in (200, 201), itv)
mail = last_mail_for(cand_mail)
check('e-mail d’invitation via modèle (détails + lien)', 'Invitation à un entretien' in mail and 'visio.example.org' in mail
      and '/candidat/candidatures/' in mail, mail[:400])

s, notes = req('GET', '/notifications?page=0&size=20', cand)
check('notification candidat « Invitation à un entretien »', s == 200 and any(n['type'] == 'ENTRETIEN_INVITATION' for n in notes['content']), notes)
s, cnt = req('GET', '/notifications/unread-count', cand)
check('compteur non lues candidat > 0', s == 200 and cnt.get('count', 0) > 0, cnt)

s, its = req('GET', f'/candidate/applications/{app1}/interviews', cand)
iv = its[0] if s == 200 and its else {}
s, r = req('POST', f'/candidate/applications/{app1}/interviews/{iv.get("id")}/response', cand,
           {'version': iv.get('version'), 'response': 'ACCEPTE'})
check('le candidat accepte l’entretien', s == 200 and r.get('status') == 'CONFIRME', r)
s, r = req('POST', f'/candidate/applications/{app1}/interviews/{iv.get("id")}/response', cand,
           {'version': iv.get('version'), 'response': 'REFUSE'})
check('réponse avec une version périmée refusée (409)', s == 409, r)

# ======================= Messagerie =======================
s, th = req('POST', f'/company/applications/{app1}/messages', admin, {'body': 'Bonjour Awa, merci pour votre candidature.'})
check('message recruteur → candidat', s == 201 and len(th['messages']) == 1, th)
check('e-mail « Nouveau message » sans le contenu', 'Nouveau message' in last_mail_for(cand_mail)
      and 'merci pour votre candidature' not in last_mail_for(cand_mail))
s, th = req('GET', f'/candidate/applications/{app1}/messages', cand)
check('le candidat lit le fil', s == 200 and th['messages'][0]['authorName'].startswith('Verif SA'), th)
s, th = req('POST', f'/candidate/applications/{app1}/messages', cand, {'body': 'Merci, à bientôt !'})
check('réponse du candidat', s == 201 and len(th['messages']) == 2, th)
s, th = req('GET', f'/company/applications/{app1}/messages', admin)
check('le recruteur voit « Lu » sur son message', s == 200 and th['messages'][0]['read'] is True, th)

s, r = req('POST', f'/company/jobs/{job_id}/applications/bulk-message', admin,
           {'applicationIds': [app1, app2], 'body': 'Bonjour {prenom}, point d’étape pour {poste}.'})
check('message groupé (2 envoyés)', s == 200 and r.get('sent') == 2, r)
s, r = req('POST', f'/company/jobs/{job_id}/applications/bulk-message', admin,
           {'applicationIds': [app1], 'body': 'Bonjour {societe}'})
check('message groupé avec variable inconnue refusé (422)', s == 422, r)
s, th = req('GET', f'/candidate/applications/{app1}/messages', cand)
check('variables remplacées dans le message groupé', s == 200 and any('Bonjour Awa, point' in m['body'] for m in th['messages']), th)

# ======================= Évaluation =======================
s, ev = req('POST', f'/company/applications/{app1}/evaluations', admin, {'templateId': None, 'interviewId': None})
check('création d’évaluation (grille standard)', s in (200, 201) and len(ev.get('scores', [])) == 4, ev)
scores = [{'scoreId': x['id'], 'score': n, 'comment': None} for x, n in zip(ev['scores'], [5, 4, 3, 4])]
s, r = req('POST', f'/company/applications/{app1}/evaluations/{ev["id"]}/submit', admin,
           {'version': ev['version'], 'opinion': 'FAVORABLE', 'comment': 'Bon profil', 'scores': scores})
check('soumission de l’évaluation (score 80)', s == 200 and float(r.get('score') or 0) == 80.0, r)
s, lst = req('GET', f'/company/jobs/{job_id}/applications?page=0&size=20', admin)
row = next((a for a in lst['content'] if a['id'] == app1), {})
check('score global visible dans la liste', s == 200 and float(row.get('score') or 0) == 80.0 and not row.get('scoreHidden'), row)

# ======================= Tests en ligne =======================
s, q1 = req('POST', '/company/test-questions', admin, {'type': 'QCM_UNIQUE', 'statement': '2 + 2 = ?', 'points': 2,
            'category': 'Maths', 'options': [{'label': '3', 'correct': False}, {'label': '4', 'correct': True}]})
check('question QCM', s == 201, q1)
s, q2 = req('POST', '/company/test-questions', admin, {'type': 'TEXTE', 'statement': 'Présentez-vous.', 'points': 3,
            'category': 'Général', 'options': []})
check('question ouverte', s == 201, q2)
s, bad = req('POST', '/company/test-questions', admin, {'type': 'QCM_UNIQUE', 'statement': 'x', 'points': 1,
             'options': [{'label': 'a', 'correct': True}, {'label': 'b', 'correct': True}]})
check('QCM unique à deux bonnes réponses refusé (422)', s == 422, bad)
s, test = req('POST', '/company/tests', admin, {'title': 'Test de base', 'instructions': 'Bonne chance',
              'durationMinutes': 10, 'questionIds': [q1['id'], q2['id']]})
check('création du test (5 points)', s == 201 and test.get('totalPoints') == 5, test)
s, att = req('POST', f'/company/applications/{app1}/tests', admin, {'testId': test['id'], 'deadlineDays': 7, 'message': None})
check('envoi du test', s == 201 and att.get('status') == 'ENVOYE', att)
s, r = req('POST', f'/company/applications/{app1}/tests', admin, {'testId': test['id'], 'deadlineDays': 7, 'message': None})
check('second envoi du même test refusé (409)', s == 409, r)
s, r = req('PUT', f'/company/tests/{test["id"]}', admin, {'title': 'x', 'instructions': None, 'durationMinutes': 10,
           'questionIds': [q1['id']]})
check('test envoyé non modifiable (422)', s == 422, r)
m = re.search(r'/test/([A-Za-z0-9_-]{30,})', last_mail_for(cand_mail))
token = m.group(1) if m else None
check('lien du test dans l’e-mail', token is not None, last_mail_for(cand_mail)[:300])

s, pv = req('GET', f'/public/tests/{token}')
check('page publique du test (sans connexion)', s == 200 and pv['status'] == 'ENVOYE' and pv['questions'] == [], pv)
s, pv = req('POST', f'/public/tests/{token}/start')
check('démarrage + minuteur serveur', s == 200 and pv['status'] == 'COMMENCE' and 0 < pv['remainingSeconds'] <= 600, pv)
check('aucune bonne réponse envoyée au candidat', all('correct' not in o for q in pv['questions'] for o in q['options']), pv)
qcm = next(q for q in pv['questions'] if q['type'] == 'QCM_UNIQUE')
txt = next(q for q in pv['questions'] if q['type'] == 'TEXTE')
good = next(o['id'] for o in qcm['options'] if o['label'] == '4')
s, r = req('PUT', f'/public/tests/{token}/answers', body={'answerId': qcm['answerId'], 'selectedOptionIds': [good], 'answerText': None})
check('sauvegarde automatique d’une réponse', s == 204, r)
s, pv = req('POST', f'/public/tests/{token}/submit', body={'answers': [
    {'answerId': txt['answerId'], 'selectedOptionIds': [], 'answerText': 'Je suis Awa.'}]})
check('remise du test', s == 200 and pv['status'] == 'TERMINE', pv)
s, r = req('PUT', f'/public/tests/{token}/answers', body={'answerId': qcm['answerId'], 'selectedOptionIds': [], 'answerText': None})
check('réponse après remise refusée (422)', s == 422, r)

s, det = req('GET', f'/company/applications/{app1}/tests/{att["id"]}', admin)
check('QCM corrigé automatiquement (2/2)', s == 200 and det['attempt']['autoScore'] == 2 and det['attempt']['ungradedCount'] == 1, det)
open_ans = next(a for a in det['answers'] if a['type'] == 'TEXTE')
s, det = req('PUT', f'/company/applications/{app1}/tests/{att["id"]}/answers/{open_ans["answerId"]}/grade', admin,
             {'points': 2.5, 'comment': 'Correct'})
check('correction manuelle → CORRIGE 90 %', s == 200 and det['attempt']['status'] == 'CORRIGE'
      and float(det['attempt']['scorePercent']) == 90.0, det)
s, r = req('PUT', f'/company/applications/{app1}/tests/{att["id"]}/answers/{open_ans["answerId"]}/grade', admin,
           {'points': 9, 'comment': None})
check('note au-delà du maximum refusée (422)', s == 422, r)

# ======================= Comparaison =======================
s, cmp_ = req('GET', f'/company/jobs/{job_id}/applications/compare?ids={app1},{app2}', admin)
ok = s == 200 and len(cmp_['candidates']) == 2
c1 = cmp_['candidates'][0] if ok else {}
check('comparaison de 2 candidats', ok and float(c1.get('globalScore') or 0) == 80.0
      and c1['tests'][0]['scorePercent'] == 90.0 and len(cmp_['criteria']) == 4, cmp_)
s, r = req('GET', f'/company/jobs/{job_id}/applications/compare?ids={app1}', admin)
check('comparaison d’un seul candidat refusée (422)', s == 422, r)

# ======================= Modèles d’e-mails =======================
s, tpls = req('GET', '/company/email-templates', admin)
check('6 modèles d’e-mails', s == 200 and len(tpls) == 6, tpls)
s, r = req('PUT', '/company/email-templates/TEST_ENVOI', admin, {'subject': 'Test {poste}', 'body': 'Bonjour {prenom}'})
check('modèle sans {lien} refusé (422)', s == 422 and '{lien}' in json.dumps(r, ensure_ascii=False), r)
s, r = req('PUT', '/company/email-templates/REJET', admin, {'subject': 'Réponse – {poste}', 'body': 'Bonjour {prénom}, désolé. {entreprise}'})
check('modèle de refus personnalisé', s == 200 and r.get('customized'), r)
s, r = req('POST', '/company/email-templates/REJET/preview', admin, {'subject': 'Réponse – {poste}', 'body': 'Bonjour {prénom}'})
check('aperçu du modèle', s == 200 and 'Bonjour Awa' in r.get('body', ''), r)

# ======================= Rejet (RG6) + notification =======================
reject = next(x for x in stages if x['kind'] == 'REJET')
s, prev = req('GET', f'/company/applications/{app2}/rejection-message', admin)
check('message de refus issu du modèle personnalisé', s == 200 and prev.get('body', '').startswith('Bonjour Koffi, désolé.'), prev)
s, r = req('PUT', f'/company/applications/{app2}/stage', admin, {'stageId': reject['id'], 'reason': 'Profil junior',
           'notifyCandidate': True, 'candidateMessage': None})
check('rejet de la 2e candidature', s == 200 and r.get('status') == 'REJETEE', r)
s, r = req('POST', f'/company/applications/{app2}/messages', admin, {'body': 'encore un mot'})
check('message impossible après rejet (422)', s == 422, r)

# ======================= Préférences =======================
s, prefs = req('GET', '/notifications/preferences', cand)
check('préférences candidat (types candidat uniquement)', s == 200 and all(p['type'] not in ('MENTION', 'TEST_REMIS') for p in prefs), prefs)
s, prefs = req('PUT', '/notifications/preferences', cand, {'preferences': [
    {'type': 'MESSAGE_RECU', 'inApp': False, 'email': False}, {'type': 'TEST_RECU', 'inApp': True, 'email': False}]})
msg = next(p for p in prefs if p['type'] == 'MESSAGE_RECU')
tst = next(p for p in prefs if p['type'] == 'TEST_RECU')
check('préférence enregistrée, e-mail indispensable non désactivable', s == 200 and not msg['inApp'] and not msg['email'] and tst['email'], prefs)
before = req('GET', '/notifications/unread-count', cand)[1]['count']
req('POST', f'/company/applications/{app1}/messages', admin, {'body': 'Message après préférences'})
after = req('GET', '/notifications/unread-count', cand)[1]['count']
check('message reçu sans notification (préférence respectée)', after == before, (before, after))
s, r = req('POST', '/notifications/read-all', cand)
check('tout marquer comme lu', s == 200 and req('GET', '/notifications/unread-count', cand)[1]['count'] == 0, r)

# ======================= Bilan =======================

finish()
