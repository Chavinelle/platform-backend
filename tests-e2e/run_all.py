"""
Lance toute la suite de bout en bout et affiche un résumé.

  python tests-e2e/run_all.py            tous les tests
  python tests-e2e/run_all.py --quick    sans le test lent des rappels (test_11, jusqu'à 5 min)
  python tests-e2e/run_all.py 05 08      seulement les tests dont le nom contient « 05 » ou « 08 »

Code de sortie : 0 si tout est vert. Le détail de chaque test est dans tests-e2e/out/<test>.log.
"""
import glob, os, re, subprocess, sys, time

sys.stdout.reconfigure(encoding='utf-8')
HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, 'out')
SLOW = ('test_11',)

args = [a for a in sys.argv[1:] if not a.startswith('--')]
quick = '--quick' in sys.argv
tests = sorted(glob.glob(os.path.join(HERE, 'test_*.py')))
if args:
    tests = [t for t in tests if any(a in os.path.basename(t) for a in args)]
if quick:
    tests = [t for t in tests if not os.path.basename(t).startswith(SLOW)]
os.makedirs(OUT, exist_ok=True)

rows, failed = [], 0
for t in tests:
    name = os.path.basename(t)[:-3]
    print(f'… {name}', flush=True)
    start = time.time()
    p = subprocess.run([sys.executable, '-I', t], capture_output=True, text=True, encoding='utf-8', errors='replace')
    with open(os.path.join(OUT, name + '.log'), 'w', encoding='utf-8') as f:
        f.write(p.stdout + p.stderr)
    m = re.search(r'(\d+)/(\d+) vérifications réussies', p.stdout)
    ok, total = (int(m.group(1)), int(m.group(2))) if m else (0, 0)
    skipped = p.stdout.count('\nSKIP ') + p.stdout.startswith('SKIP ')
    status = 'OK' if p.returncode == 0 and m else 'ÉCHEC'
    if status != 'OK':
        failed += 1
        reason = (p.stdout + p.stderr).strip().splitlines()[-1:] or ['']
        print('   ', reason[0][:200])
    rows.append((name, status, f'{ok}/{total}', skipped, time.time() - start))

print('\n{:<36} {:<6} {:>9} {:>6} {:>7}'.format('Test', 'État', 'Vérif.', 'Ignor.', 'Durée'))
for name, status, score, skipped, secs in rows:
    print('{:<36} {:<6} {:>9} {:>6} {:>6.0f}s'.format(name, status, score, skipped or '', secs))
total_ok = sum(int(r[2].split('/')[0]) for r in rows)
total_all = sum(int(r[2].split('/')[1]) for r in rows)
print(f'\n{total_ok}/{total_all} vérifications réussies dans {len(rows)} test(s) ; {failed} test(s) en échec.')
sys.exit(1 if failed else 0)
