"""Droit à l'effacement (11.8) : par le candidat, puis par le super administrateur.

Toutes les données du candidat contiennent un marqueur unique ; après l'effacement, ce marqueur ne doit plus figurer
dans AUCUNE colonne texte d'AUCUNE table du schéma de test, ni dans les exports, ni sur le disque.
"""
import io
import json
import os
import sys
import urllib.error
import urllib.request
import uuid
import zipfile
from datetime import datetime, timedelta

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from common import *  # noqa: E402,F401,F403

MARK = 'Zq' + RUN                                   # marqueur du candidat (le RUN seul figure aussi dans les noms d'entreprise)
UPLOADS = os.path.join(OUT, 'uploads')


def upload(token, path, filename, ctype, content, fields):
    """Envoi d'un fichier (le multipart de common.py n'a pas de nom de fichier)."""
    b = 'B' + uuid.uuid4().hex
    body = b''.join(f'--{b}\r\nContent-Disposition: form-data; name="{k}"\r\n\r\n{v}\r\n'.encode() for k, v in fields.items())
    body += (f'--{b}\r\nContent-Disposition: form-data; name="file"; filename="{filename}"\r\n'
             f'Content-Type: {ctype}\r\n\r\n').encode() + content + f'\r\n--{b}--\r\n'.encode()
    r = urllib.request.Request(API + path, data=body, method='POST', headers={
        'Authorization': 'Bearer ' + token, 'Content-Type': 'multipart/form-data; boundary=' + b})
    try:
        with urllib.request.urlopen(r) as resp:
            return resp.status, json.loads(resp.read() or b'null')
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode('utf-8', 'replace')


def leftovers(needle):
    """Colonnes texte (toutes les tables du schéma de test) qui contiennent encore {needle}."""
    _, cols, _ = psql(f"SELECT table_name || '|' || column_name FROM information_schema.columns "
                      f"WHERE table_schema = '{SCHEMA}' AND data_type IN ('text', 'character varying', 'jsonb') "
                      f"AND table_name NOT LIKE 'flyway%'")
    parts = [f"SELECT '{t}.{c}' FROM \"{t}\" WHERE \"{c}\"::text ILIKE '%{needle}%'"
             for t, c in (line.split('|') for line in cols.splitlines() if '|' in line)]
    code, out, err = psql(' UNION ALL '.join(parts))
    return sorted(set(out.splitlines())) if code == 0 else [f'ERREUR SQL : {err}']


def xlsx_text(data):
    with zipfile.ZipFile(io.BytesIO(data)) as z:
        return ' '.join(z.read(n).decode('utf-8', 'replace') for n in z.namelist() if n.endswith('.xml'))


PDF = b'%PDF-1.4\n1 0 obj<<>>endobj\ntrailer<<>>\n%%EOF\n'

# ======================= Préparation : un candidat avec des données partout =======================
admin, cid = validated_company('Erase')
job1 = published_job(admin, 'Poste effacement 1')
job2 = published_job(admin, 'Poste effacement 2')
job3 = published_job(admin, 'Poste effacement 3')

cand_mail = f'awa.{MARK.lower()}@verif.test'
cand = register_and_login('candidate', 'Awa', MARK, cand_mail)
phone = '+229 97 ' + str(uuid.uuid4().int)[:6]
req('PUT', '/candidate/profile', cand, {'firstName': 'Awa', 'lastName': MARK, 'phone': phone, 'city': 'Cotonou',
                                       'country': 'Bénin', 'headline': f'Développeuse {MARK}', 'summary': f'Résumé {MARK}',
                                       'linkedinUrl': f'https://linkedin.com/in/{MARK}', 'mobile': True})
s, doc = upload(cand, '/candidate/documents', f'CV-{MARK}.pdf', 'application/pdf', PDF, {'type': 'CV'})
check('CV déposé', s == 201, doc)
req('POST', '/candidate/experiences', cand, {'jobTitle': f'Stage {MARK}', 'companyName': f'Ancienne {MARK}',
                                            'startDate': '2023-01-01', 'currentJob': False})
req('POST', '/candidate/skills', cand, {'name': f'Kotlin-{MARK}', 'level': 'AVANCE'})
req('PUT', f'/candidate/saved-jobs/{job3}', cand)

s, app1 = req('POST', f'/candidate/jobs/{job1}/applications', cand,
              {'coverLetter': f'Lettre de {MARK}', 'consent': True, 'answers': []})
check('candidature sur la plateforme', s in (200, 201), app1)
app1 = app1.get('id') if isinstance(app1, dict) else None
app2 = manual_application(admin, job2, 'Awa', MARK, cand_mail)       # même e-mail : rattachée au compte du candidat

s, parts = req('GET', f'/company/applications/{app1}/interviews/participants', admin)
admin_id = parts[0]['id'] if s == 200 and parts else None
req('POST', f'/company/applications/{app1}/messages', admin, {'body': f'Bonjour Awa {MARK}, merci.'})
req('POST', f'/candidate/applications/{app1}/messages', cand, {'body': f'Merci ! {MARK}'})
req('POST', f'/company/applications/{app1}/notes', admin, {'content': f'Très bon profil, {MARK}', 'mentionIds': []})
req('PUT', f'/company/applications/{app1}/tags', admin, {'tags': [f'tag-{MARK}']})
req('PUT', f'/company/applications/{app1}/rating', admin, {'rating': 4})
starts = (datetime.now() + timedelta(days=3)).replace(hour=10, minute=0, second=0, microsecond=0)
s, itv = req('POST', f'/company/applications/{app1}/interviews', admin, {
    'type': 'VISIO', 'startsAt': starts.strftime('%Y-%m-%dT%H:%M:%S'), 'durationMinutes': 30,
    'meetingUrl': 'https://visio.example.org/x', 'participantIds': [admin_id]})
check('entretien prévu', s in (200, 201), itv)
s, entry = req('POST', '/company/talent-pool', admin, {'applicationId': app2, 'note': f'Vivier {MARK}', 'tags': [f'v-{MARK}']})
check('ajout au vivier', s in (200, 201), entry)

check('le marqueur est bien présent en base avant l\'effacement', len(leftovers(MARK)) >= 10, leftovers(MARK))
_, files, _ = psql(f"SELECT 'documents/' || d.stored_name FROM documents d JOIN candidate_profiles p ON p.id = d.profile_id "
                   f"WHERE p.last_name = '{MARK}' UNION ALL SELECT 'applications/' || ad.stored_name FROM application_documents ad "
                   f"WHERE ad.application_id IN ({app1}, {app2})")
files = files.splitlines()
check('fichiers présents sur le disque (CV du profil et copie jointe à la candidature)',
      len(files) >= 2 and all(os.path.exists(os.path.join(UPLOADS, f)) for f in files), files)
stats_before = req('GET', '/company/stats', admin)[1]['totals']

# ======================= Garde-fous =======================
s, r = req('POST', '/candidate/account/erase', cand, {'password': 'Mauvais123', 'confirmation': 'SUPPRIMER'})
check('mot de passe incorrect → refus (422)', s == 422, (s, r))
s, r = req('POST', '/candidate/account/erase', cand, {'password': 'Secret123', 'confirmation': 'oui'})
check('confirmation autre que « SUPPRIMER » → refus (422)', s == 422, (s, r))
s, _ = req('POST', '/candidate/account/erase', admin, {'password': 'Secret123', 'confirmation': 'SUPPRIMER'})
check('route réservée aux candidats (entreprise → 403)', s == 403, s)

# ======================= Effacement par le candidat =======================
s, r = req('POST', '/candidate/account/erase', cand, {'password': 'Secret123', 'confirmation': 'SUPPRIMER'})
check('effacement demandé par le candidat → 204', s == 204, (s, r))
mail = last_mail_for(cand_mail)
check('e-mail de confirmation envoyé à l\'ancienne adresse', 'Vos données ont été supprimées' in mail, mail[:300])

s, _ = req('GET', '/candidate/applications', cand)
check('ancien jeton refusé dès la requête suivante', s in (401, 403), s)
s, _ = req('POST', '/auth/login', body={'email': cand_mail, 'password': 'Secret123'})
check('connexion impossible avec l\'ancienne adresse', s in (401, 403), s)

left = leftovers(MARK)
check('aucune trace du marqueur dans toute la base (toutes tables, toutes colonnes texte)', left == [], left)
left = leftovers(cand_mail)
check('aucune trace de l\'adresse e-mail (journal d\'audit compris)', left == [], left)
left = leftovers(phone.replace('+', ''))
check('aucune trace du numéro de téléphone', left == [], left)
check('fichiers supprimés du disque', not any(os.path.exists(os.path.join(UPLOADS, f)) for f in files), files)

s, d = req('GET', f'/company/applications/{app1}', admin)
cand_view = json.dumps(d, ensure_ascii=False)
check('l\'entreprise voit « Candidat supprimé », sans coordonnées ni documents',
      s == 200 and 'Candidat' in cand_view and 'supprimé' in cand_view and MARK not in cand_view and not d.get('documents'), cand_view[:500])
check('candidature en cours → retirée', d.get('status') == 'RETIREE', d.get('status'))
s, th = req('GET', f'/company/applications/{app1}/messages', admin)
check('messages vidés (trace conservée)', s == 200 and th['messages'] and all(MARK not in m['body'] for m in th['messages']), th)
s, ivs = req('GET', f'/company/applications/{app1}/interviews', admin)
iv_list = ivs if isinstance(ivs, list) else ivs.get('interviews', ivs.get('content', []))
check('entretien prévu → annulé', s == 200 and all(i['status'] == 'ANNULE' for i in iv_list) and iv_list, ivs)
s, pool = req('GET', '/company/talent-pool', admin)
check('retiré du vivier de l\'entreprise', s == 200 and pool.get('totalElements') == 0, pool)

s, h, body = get_binary(f'/company/jobs/{job1}/applications/export?format=XLSX', admin)
check('export Excel des candidatures : plus de nom ni d\'e-mail', s == 200 and MARK not in xlsx_text(body)
      and cand_mail not in xlsx_text(body), s)
s, h, body = get_binary(f'/company/jobs/{job1}/applications/export?format=CSV', admin)
check('export CSV : plus de nom ni d\'e-mail', s == 200 and MARK.encode() not in body, s)

stats_after = req('GET', '/company/stats', admin)[1]['totals']
check('statistiques : candidatures reçues inchangées, les deux en cours comptées comme retirées',
      stats_after['applications'] == stats_before['applications']
      and stats_after['withdrawn'] == stats_before['withdrawn'] + 2, (stats_before, stats_after))

sa = superadmin_token()
s, logs = req('GET', '/admin/audit?action=COMPTE_EFFACE&page=0&size=50', sa)
mine = [e for e in logs.get('content', []) if e.get('targetId') and str(e.get('actorEmail', '')).startswith('compte-efface-')]
check('journal d\'audit : effacement inscrit, auteur pseudonymisé', s == 200 and mine, logs)

# le déclencheur n'accepte que la pseudonymisation, rien d'autre
code, _, err = psql("UPDATE audit_logs SET detail = 'x' WHERE id = (SELECT max(id) FROM audit_logs)")
check('journal d\'audit : toute autre modification reste refusée', code != 0 and 'audit_logs_protect' in err, err)
code, _, err = psql("UPDATE audit_logs SET actor_email = 'compte-efface-999999999@anonyme.invalid' "
                    "WHERE id = (SELECT max(id) FROM audit_logs WHERE actor_id IS NOT NULL AND actor_id <> 999999999)")
check('journal d\'audit : pseudonyme d\'un autre compte refusé', code != 0, err)

# ======================= Effacement par le super administrateur =======================
b_mail = f'koffi.{MARK.lower()}b@verif.test'
app_b = manual_application(admin, job3, 'Koffi', MARK + 'B', b_mail)
s, users = req('GET', f'/admin/users?q={MARK.lower()}b', sa)
b_id = users['content'][0]['id'] if s == 200 and users.get('content') else None
s, r = req('POST', f'/admin/users/{b_id}/erase', sa, {'reason': ''})
check('effacement par l\'admin : référence de la demande obligatoire', s == 400, (s, r))
s, item = req('POST', f'/admin/users/{b_id}/erase', sa, {'reason': 'Demande écrite reçue par courrier le 24/11'})
check('effacement par l\'admin → compte anonymisé, désactivé, daté',
      s == 200 and item['firstName'] == 'Candidat' and item['status'] == 'DESACTIVE' and item['erasedAt'], item)
s, r = req('POST', f'/admin/users/{b_id}/erase', sa, {'reason': 'encore'})
check('deuxième effacement refusé (422)', s == 422, (s, r))
s, r = req('PUT', f'/admin/users/{b_id}/status', sa, {'status': 'ACTIF'})
check('un compte effacé ne peut pas être réactivé', s == 422 and 'effacées' in str(r), (s, r))
s, r = req('POST', f'/admin/users/{admin_id}/erase', sa, {'reason': 'test'})
check('un membre d\'entreprise ne s\'efface pas ici (422)', s == 422, (s, r))
left = leftovers(MARK + 'B')
check('candidat effacé par l\'admin : aucune trace dans la base', left == [], left)

finish()
