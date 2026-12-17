"""Sessions et connexion : session glissante, verrouillage sans coupure de session, messages qui ne révèlent rien,
fermeture des sessions après réinitialisation du mot de passe ; notifications du candidat selon le déplacement."""
import json, os, re, sys, time, urllib.request

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from common import *  # noqa: E402,F401,F403

INCORRECT = 'E-mail ou mot de passe incorrect'

# ---------- Session glissante ----------
mail = f'session.{RUN}@verif.test'
token = register_and_login('candidate', 'Sam', 'Session', mail)
s, r = req('POST', '/session/refresh', token)
check('session : renouvellement du jeton (nouveau jeton, rôle actuel)',
      s == 200 and r.get('accessToken') and r.get('role') == 'CANDIDAT', (s, r))
s, _ = req('POST', '/session/refresh')
check('session : renouvellement sans jeton refusé (401)', s == 401, s)
token2 = r.get('accessToken') if isinstance(r, dict) else None
s, _ = req('GET', '/candidate/profile', token2)
check('session : le jeton renouvelé donne accès', s == 200, s)

# ---------- Verrouillage : bloque les connexions, pas la session ouverte ----------
for _ in range(5):
    req('POST', '/auth/login', body={'email': mail, 'password': 'Mauvais123'})
s, r = req('POST', '/auth/login', body={'email': mail, 'password': 'Mauvais123'})
check('verrouillé + mauvais mot de passe : message neutre (rien ne révèle le verrouillage)',
      s == 401 and INCORRECT in str(r) and 'verrouill' not in str(r), (s, r))
s, r = req('POST', '/auth/login', body={'email': mail, 'password': 'Secret123'})
check('verrouillé + bon mot de passe : verrouillage annoncé', s != 200 and 'verrouill' in str(r), (s, r))
s, _ = req('GET', '/candidate/profile', token2)
check('verrouillage : la session déjà ouverte continue (pas de coupure par un tiers)', s == 200, s)

# ---------- Compte inconnu / suspendu : même message qu'un mauvais mot de passe ----------
s, r = req('POST', '/auth/login', body={'email': f'inconnu.{RUN}@verif.test', 'password': 'Secret123'})
check('compte inconnu : message neutre', s == 401 and INCORRECT in str(r), (s, r))
mail_s = f'suspendu.{RUN}@verif.test'
register_and_login('candidate', 'Sue', 'Suspendue', mail_s)
uid = req('POST', '/auth/login', body={'email': mail_s, 'password': 'Secret123'})[1]['userId']
sa = superadmin_token()
req('PUT', f'/admin/users/{uid}/status', sa, {'status': 'SUSPENDU', 'reason': 'Test'})
s, r = req('POST', '/auth/login', body={'email': mail_s, 'password': 'Mauvais123'})
check('compte suspendu + mauvais mot de passe : message neutre', s == 401 and INCORRECT in str(r) and 'suspendu' not in str(r), (s, r))
s, r = req('POST', '/auth/login', body={'email': mail_s, 'password': 'Secret123'})
check('compte suspendu + bon mot de passe : suspension annoncée', s != 200 and 'suspendu' in str(r), (s, r))

# ---------- Réinitialisation du mot de passe : les sessions ouvertes sont fermées ----------
mail_r = f'reset.{RUN}@verif.test'
old = register_and_login('candidate', 'Rex', 'Reset', mail_r)
time.sleep(1.1)   # le jeton est daté à la seconde
s, _ = req('POST', '/auth/forgot-password', body={'email': mail_r})
code = None
for _ in range(20):
    m = re.search(r'code de r\S+ est : (\d{6})', last_mail_for(mail_r))
    if m:
        code = m.group(1)
        break
    time.sleep(0.5)
s, r = req('POST', '/auth/reset-password', body={'email': mail_r, 'code': code, 'newPassword': 'Nouveau456'})
check('réinitialisation du mot de passe', s in (200, 204), (s, r, code))
s, _ = req('GET', '/candidate/profile', old)
check('après réinitialisation : l\'ancien jeton est refusé (401)', s == 401, s)
s, r = req('POST', '/auth/login', body={'email': mail_r, 'password': 'Nouveau456'})
s2, _ = req('GET', '/candidate/profile', r.get('accessToken') if isinstance(r, dict) else None)
check('après réinitialisation : nouvelle connexion valable', s == 200 and s2 == 200, (s, s2))

# ---------- Notifications du candidat selon le déplacement ----------
admin, _cid = validated_company('Notif')
job = published_job(admin, 'Poste notifications')
cand_mail = f'notif.cand.{RUN}@verif.test'
cand = register_and_login('candidate', 'Nina', 'Notif', cand_mail)
b = 'B' + RUN
body = (f'--{b}\r\nContent-Disposition: form-data; name="type"\r\n\r\nCV\r\n'
        f'--{b}\r\nContent-Disposition: form-data; name="file"; filename="cv.pdf"\r\n'
        f'Content-Type: application/pdf\r\n\r\n').encode() + b'%PDF-1.4\n%%EOF\n' + f'\r\n--{b}--\r\n'.encode()
with urllib.request.urlopen(urllib.request.Request(API + '/candidate/documents', data=body, method='POST', headers={
        'Authorization': 'Bearer ' + cand, 'Content-Type': 'multipart/form-data; boundary=' + b})) as resp:
    check('CV déposé', resp.status == 201, resp.status)
s, a = req('POST', f'/candidate/jobs/{job}/applications', cand, {'coverLetter': 'Motivée', 'answers': [], 'consent': True})
app = a.get('id') if isinstance(a, dict) else None
check('candidature déposée', s in (200, 201) and app, (s, a))
s, stages = req('GET', f'/company/jobs/{job}/pipeline', admin)
stages = stages.get('stages', stages) if isinstance(stages, dict) else stages
line = sorted((x for x in stages if x['kind'] != 'REJET'), key=lambda x: x['sortOrder'])
reject = next(x for x in stages if x['kind'] == 'REJET')


def titles():
    time.sleep(0.5)
    rc, out, err = psql(f"SELECT string_agg(n.title, ' | ' ORDER BY n.id) FROM notifications n JOIN users u ON u.id = n.user_id "
                        f"WHERE u.email = '{cand_mail}' AND n.notification_type = 'CANDIDATURE_ETAPE'")
    return [t for t in (out or '').split(' | ') if t]


move = lambda st, reason=None, notify=False: req('PUT', f'/company/applications/{app}/stage', admin,
                                                 {'stageId': st['id'], 'reason': reason, 'notifyCandidate': notify,
                                                  'candidateMessage': None})
move(line[1])
t = titles()
check('étape suivante : « Votre candidature avance »', t[-1:] == ['Votre candidature avance'], t)
move(line[0], 'Erreur de manipulation')
t = titles()
check('retour en arrière : pas présenté comme une avancée', len(t) == 2 and t[-1] == "Votre candidature a changé d'étape", t)
move(reject, 'Profil écarté')
s, r = req('POST', f'/company/applications/{app}/reopen', admin, {'reason': 'Le poste a évolué'})
t = titles()
check('rejet sans message puis réouverture : aucune notification de plus', s == 200 and len(t) == 2, (s, t))

finish()
