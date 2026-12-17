# Générateur du guide du code (`docs/Guide_du_code.pdf`)

Le guide explique chaque fichier du backend et du frontend. Il est construit à partir du code lui-même : à regénérer
après des modifications.

```bash
pip install -r docs/guide-code/requirements.txt   # une seule fois (reportlab)
python docs/guide-code/generer.py                  # depuis platform-backend ; environ 40 secondes
```

Le frontend doit être dans le dossier voisin `plateform-frontend`. Les polices utilisées sont celles de Windows
(Segoe UI, Consolas) ; sur un autre système, indiquer le dossier qui les contient dans la variable `GUIDE_FONTS`.

| Fichier | Rôle |
|---|---|
| `generer.py` | Lance les deux étapes, puis signale les fichiers qui n'ont pas encore de description |
| `extract.py` | Lit le code (commentaires, classes, méthodes et leur corps, routes, champs, migrations, tests) → `.cache/files.json` |
| `build.py` | Met en page le PDF : sommaire, chapitres expliqués, fiche de chaque fichier |
| `explain.py` | Les 16 extraits de code commentés de la première partie (le code est relu dans les fichiers à chaque génération) |
| `descriptions.py` | Rôle des fichiers qui n'ont pas de commentaire de description dans le code |

**Ajouter un fichier.** Le plus simple est d'écrire un commentaire `/** … */` au-dessus de la classe (Java) ou du
`@Component` / de la classe (TypeScript) : il est repris automatiquement. Sinon, ajouter une ligne dans
`descriptions.py`. `generer.py` liste les fichiers encore sans description.

**Si un extrait de la première partie ne se trouve plus** (méthode renommée ou déplacée), `explain.py` s'arrête avec
une erreur : il suffit d'y mettre à jour le nom de la méthode ou le motif de recherche.
