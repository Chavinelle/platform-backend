"""Regénère docs/Guide_du_code.pdf à partir du code actuel du backend et du frontend.

    pip install -r docs/guide-code/requirements.txt     (une seule fois)
    python docs/guide-code/generer.py                    (depuis platform-backend)

Le frontend doit se trouver à côté du backend (dossier plateform-frontend).
"""
import os
import subprocess
import sys

HERE = os.path.dirname(os.path.abspath(__file__))


def main():
    env = dict(os.environ, PYTHONIOENCODING='utf-8')
    print('1/2 Lecture du code…')
    subprocess.run([sys.executable, os.path.join(HERE, 'extract.py')], check=True, env=env)
    print('2/2 Construction du PDF…')
    subprocess.run([sys.executable, os.path.join(HERE, 'build.py')] + sys.argv[1:], check=True, env=env)
    # fichiers ajoutés depuis : à décrire dans descriptions.py s'ils n'ont pas de commentaire
    sys.path.insert(0, HERE)
    sys.argv = [sys.argv[0], os.devnull]
    import build
    missing = [f['path'] for f in build.FILES
               if (f['lang'] == 'java' and not build.java_description(f))
               or (f['lang'] == 'ts' and not (f.get('doc') or build.D.get(build.key_of(f))))]
    if missing:
        print(f'\n{len(missing)} fichier(s) sans description : ajoutez un commentaire /** … */ dans le code, '
              'ou une ligne dans docs/guide-code/descriptions.py :')
        for p in missing:
            print('  ' + p)


if __name__ == '__main__':
    main()
