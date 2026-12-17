"""Acceptation des conditions à l'inscription (10.7)."""
import io, json, os, re, sys, time, zipfile, urllib.request, urllib.error
from datetime import date, datetime, timedelta

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from common import *  # noqa: E402,F401,F403


for kind, extra in (('candidate', {}), ('company', {'companyName': f'Terms SA {RUN}'})):
    mail = f'terms.{kind}.{RUN}@verif.test'
    body = {'firstName': 'Tom', 'lastName': 'Terms', 'email': mail, 'password': 'Secret123', **extra}
    s, r = req('POST', f'/auth/register/{kind}', body=body)
    check(f'inscription {kind} sans acceptation refusée (400)', s == 400 and 'acceptTerms' in (r.get('fieldErrors') or {}), r)
    s, r = req('POST', f'/auth/register/{kind}', body={**body, 'acceptTerms': False})
    check(f'inscription {kind} avec acceptTerms=false refusée (400)', s == 400, r)
    s, r = req('POST', f'/auth/register/{kind}', body={**body, 'acceptTerms': True})
    check(f'inscription {kind} avec acceptation', s in (200, 201), r)
    rc, out, err = psql(f"SELECT terms_accepted_at IS NOT NULL FROM users WHERE email = '{mail}'")
    check(f'date d’acceptation enregistrée ({kind})', out == 't', (out, err))

finish()
