"""Exports Excel et PDF des rapports (9.6)."""
import io, json, os, re, sys, time, zipfile, urllib.request, urllib.error
from datetime import date, datetime, timedelta

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from common import *  # noqa: E402,F401,F403

try:
    from pypdf import PdfReader
except ImportError:
    sys.exit('Module pypdf manquant : pip install -r tests-e2e/requirements.txt')

def download(path, token):
    r = urllib.request.Request(API + path, headers={'Authorization': 'Bearer ' + token})
    try:
        with urllib.request.urlopen(r) as resp:
            return resp.status, resp.headers, resp.read()
    except urllib.error.HTTPError as e:
        return e.code, e.headers, e.read()

admin = register_and_login('company', 'Eve', 'Export', f'export.{RUN}@verif.test', {'companyName': f'Export SA {RUN}'})
psql(f"UPDATE companies SET status='VALIDEE' WHERE name='Export SA {RUN}'")
title = 'Développeur C# → Sénior 😀'
s, job = req('POST', '/company/jobs', admin, {'title': title, 'description': 'x', 'contractType': 'CDI', 'city': 'Cotonou',
             'country': 'Bénin', 'positionsCount': 1, 'skills': ['C#']})
req('PUT', f'/company/jobs/{job["id"]}/status', admin, {'status': 'PUBLIEE'})
for first in ('Afi', 'Bola', '=HYPERLINK'):
    data = {'firstName': first, 'lastName': 'Test', 'email': f'{first.strip("=").lower()}.{RUN}@verif.test', 'source': 'COOPTATION', 'consent': True}
    req('POST', f'/company/jobs/{job["id"]}/applications', admin, multipart={'data': ('application/json', json.dumps(data).encode())})

# ---- Excel ----
s, h, body = download('/company/stats/export?format=XLSX', admin)
check('export Excel (200, bon type, nom de fichier)', s == 200 and 'spreadsheetml' in h.get('Content-Type', '')
      and 'rapport-recrutement-' in h.get('Content-Disposition', ''), (s, dict(h)))
z = zipfile.ZipFile(io.BytesIO(body))
wb = z.read('xl/workbook.xml').decode()
sheets = re.findall(r'<sheet name="([^"]+)"', wb)
check('onglets Excel', sheets == ['Résumé', 'Entonnoir', 'Chronologie', 'Sources', 'Offres', 'Statuts'], sheets)
shared = z.read('xl/sharedStrings.xml').decode()
check('titre de l’offre intact dans Excel (UTF-8 complet)', 'Développeur C# → Sénior' in shared, shared[:300])
sheet1 = z.read('xl/worksheets/sheet1.xml').decode()
check('valeurs numériques en nombres (pas en texte)', '<c r="B5"' in sheet1 and 't="s"' not in re.search(r'<c r="B5"[^>]*>', sheet1).group(0), sheet1[:400])

# ---- PDF, une offre ----
s, h, body = download(f'/company/stats/export?format=PDF&jobId={job["id"]}', admin)
check('export PDF (200, application/pdf)', s == 200 and h.get('Content-Type', '').startswith('application/pdf') and body[:4] == b'%PDF', (s, dict(h)))
text = '\n'.join(p.extract_text() for p in PdfReader(io.BytesIO(body)).pages)
check('PDF : titre et accents', 'Rapport de recrutement' in text and 'Candidatures reçues' in text and 'Étapes' in text, text[:500])
check('PDF : caractères non pris en charge remplacés, pas d’erreur', 'Développeur C# ? Sénior ?' in text, text[:400])
check('PDF : 3 candidatures reçues', re.search(r'Candidatures reçues\s+3', text) is not None, text[:600])

# ---- fiche candidat (PDF), candidat ajouté à la main sans CV ----
s, apps = req('GET', f'/company/jobs/{job["id"]}/applications', admin)
first_app = (apps['content'] if isinstance(apps, dict) else apps)[0]
s, h, body = download(f'/company/applications/{first_app["id"]}/sheet', admin)
check('fiche candidat (200, PDF, nom de fichier « fiche-… »)', s == 200 and body[:4] == b'%PDF'
      and 'fiche-' in h.get('Content-Disposition', ''), (s, dict(h)))
sheet = '\n'.join(p.extract_text() for p in PdfReader(io.BytesIO(body)).pages)
check('fiche : candidature, profil vide signalé, aucun document joint',
      'CANDIDATURE' in sheet and 'aucun document joint' in sheet and 'Aucune expérience renseignée' in sheet, sheet[:500])
s, h, body = download('/company/applications/99999999/sheet', admin)
check('fiche d’une candidature inconnue ou d’une autre entreprise : 404', s == 404, s)
r = urllib.request.Request(API + f'/company/applications/{first_app["id"]}/sheet')
try:
    urllib.request.urlopen(r); anon = 200
except urllib.error.HTTPError as e:
    anon = e.code
check('fiche sans connexion : 401', anon == 401, anon)

# ---- erreurs ----
s, h, body = download('/company/stats/export?format=DOC', admin)
check('format inconnu refusé (400)', s == 400, s)
s, h, body = download('/company/stats/export?format=PDF&from=2020-01-01&to=2024-01-01', admin)
check('période trop longue refusée (422)', s == 422, s)

finish()
