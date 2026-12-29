"""Statistiques globales de la plateforme (M11) : réservées au super administrateur, chiffres agrégés et cohérents."""
import json, os, sys
from datetime import date, timedelta

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from common import *  # noqa: E402,F401,F403

# signalements des exécutions précédentes : vieillis pour ne pas buter sur la limite horaire par adresse (schéma de test)
psql("UPDATE job_reports SET created_at = created_at - INTERVAL '2 hours'")

sa = superadmin_token()
today = date.today()
# fenêtre large autour d'aujourd'hui : aucune dépendance au fuseau horaire du serveur
window = f'from={today - timedelta(days=1)}&to={today + timedelta(days=1)}'


def stats():
    s, r = req('GET', f'/admin/stats?{window}', sa)
    check('statistiques globales lues', s == 200 and isinstance(r, dict), r)
    return r


# ---- accès ----
s, r = req('GET', '/admin/stats')
check('sans connexion : refusé', s in (401, 403), r)
cand = register_and_login('candidate', 'Stat', 'Candidat', f'stat.cand.{RUN}@verif.test')
s, r = req('GET', '/admin/stats', cand)
check('candidat : refusé (403)', s == 403, r)
boss, cid = validated_company('Globstat')
s, r = req('GET', '/admin/stats', boss)
check('administrateur d’entreprise : refusé (403)', s == 403, r)

# ---- période ----
s, r = req('GET', '/admin/stats', sa)
check('période par défaut : 90 jours', s == 200 and (date.fromisoformat(r['period']['to']) - date.fromisoformat(r['period']['from'])).days == 89, r.get('period'))
check('90 jours : regroupement par semaine', r['period']['granularity'] == 'WEEK', r['period'])
s, r = req('GET', f'/admin/stats?from={today}&to={today - timedelta(days=3)}', sa)
check('dates inversées : refusées (422)', s == 422, r)
s, r = req('GET', f'/admin/stats?from={today - timedelta(days=400)}&to={today}', sa)
check('période de plus de 366 jours : refusée (422)', s == 422 and '366' in json.dumps(r, ensure_ascii=False), r)

# ---- les chiffres suivent l'activité ----
before = stats()
register_and_login('candidate', 'Nouvelle', 'Inscrite', f'stat.new.{RUN}@verif.test')
register_and_login('company', 'Paul', 'Attente', f'stat.pending.{RUN}@verif.test', {'companyName': f'Attente SA {RUN}'})
job = published_job(boss, 'Poste statistiques')
manual_application(boss, job, 'Ana', 'Stat', f'ana.stat.{RUN}@verif.test')
manual_application(boss, job, 'Bea', 'Stat', f'bea.stat.{RUN}@verif.test')
s, r = req('POST', f'/public/jobs/{job}/reports', body={'reason': 'AUTRE', 'comment': 'Test des statistiques'})
check('signalement anonyme', s in (200, 201, 204), r)
after = stats()

d = lambda f: f(after) - f(before)
# 1 candidat inscrit lui-même + 2 ajoutés à la main par le recruteur (comptes invités, non activés)
check('+3 comptes candidats créés sur la période', d(lambda x: x['accounts']['newCandidates']) == 3, (before['accounts'], after['accounts']))
check('+1 membre d’entreprise inscrit', d(lambda x: x['accounts']['newCompanyMembers']) == 1, after['accounts'])
check('+4 comptes au total', d(lambda x: x['accounts']['total']) == 4, after['accounts'])
check('+2 comptes non activés (les candidats ajoutés à la main)', d(lambda x: x['accounts']['notActivated']) == 2, after['accounts'])
check('+1 entreprise, en attente de validation', d(lambda x: x['companies']['newInPeriod']) == 1 and d(lambda x: x['companies']['pending']) == 1, after['companies'])
check('+1 offre en ligne et publiée sur la période', d(lambda x: x['jobs']['published']) == 1 and d(lambda x: x['jobs']['publishedInPeriod']) == 1, after['jobs'])
check('+2 candidatures reçues', d(lambda x: x['applications']['received']) == 2, after['applications'])
check('+1 signalement reçu et à traiter', d(lambda x: x['reports']['received']) == 1 and d(lambda x: x['reports']['open']) == 1, after['reports'])

# ---- cohérence interne ----
a = after
check('chronologie : somme des candidatures = candidatures reçues', sum(b['applications'] for b in a['timeline']) == a['applications']['received'])
check('chronologie : somme des inscriptions = nouveaux comptes',
      sum(b['signups'] for b in a['timeline']) == a['accounts']['newCandidates'] + a['accounts']['newCompanyMembers'])
check('candidatures par statut : somme = reçues', sum(x['count'] for x in a['applications']['byStatus']) == a['applications']['received'])
check('offres en ligne ≤ offres au statut « publiée » (retirées, expirées… exclues)',
      a['jobs']['published'] <= next(x['count'] for x in a['jobs']['byStatus'] if x['status'] == 'PUBLIEE'))
check('offres en ligne par secteur : somme = offres en ligne', sum(x['jobs'] for x in a['publishedBySector']) == a['jobs']['published'])
check('entreprises : total = somme des statuts', a['companies']['total'] ==
      a['companies']['validated'] + a['companies']['pending'] + a['companies']['refused'] + a['companies']['suspended'])
check('comptes : total = candidats + membres d’entreprise', a['accounts']['total'] == a['accounts']['candidates'] + a['accounts']['companyMembers'])

# ---- une offre retirée par la modération n'est plus « en ligne » (même règle que pour les visiteurs) ----
s, r = req('PUT', f'/admin/jobs/{job}/moderation', sa, {'action': 'RETIRER', 'reason': 'Test des statistiques'})
check('offre retirée par la modération', s == 200, r)
withdrawn = stats()
publiee = lambda x: next(y['count'] for y in x['jobs']['byStatus'] if y['status'] == 'PUBLIEE')
check('offre retirée : -1 offre en ligne, statut « publiée » inchangé',
      withdrawn['jobs']['published'] == after['jobs']['published'] - 1 and publiee(withdrawn) == publiee(after),
      (after['jobs'], withdrawn['jobs']))
check('offre retirée : son signalement n’est plus à traiter', withdrawn['reports']['open'] == after['reports']['open'] - 1, withdrawn['reports'])
s, r = req('GET', f'/public/jobs/{job}')
check('offre retirée : invisible pour les visiteurs', s == 404, s)

# ---- confidentialité ----
raw = json.dumps(a, ensure_ascii=False)
check('aucune adresse e-mail, aucun nom ni intitulé d’offre dans la réponse',
      '@' not in raw and RUN not in raw and not any(w in raw for w in ('Ana', 'Bea', 'Attente', 'Poste statistiques')))

finish()
