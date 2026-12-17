"""Inventaire des endpoints, lu directement dans les contrôleurs Java (utilisé par isolation_check.py)."""
import glob, os, re

CONTROLLERS = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))),
                           'src', 'main', 'java', 'platform', 'controllers')

_METHOD = re.compile(r'@(Get|Post|Put|Delete|Patch)Mapping(?:\((?:value\s*=\s*)?"([^"]*)"[^)]*\))?\s*'
                     r'(?:@[\w.]+(?:\([^)]*\))?\s*)*public\s+[\w<>?,.\s\[\]]+?\s+(\w+)\(([^{]*?)\)\s*(?:throws[^{]*)?\{(.*?)\n    \}', re.S)


def endpoints():
    """[(chemin complet, verbe, contrôleur, méthode, identification de l'appelant)]."""
    rows = []
    for f in sorted(glob.glob(os.path.join(CONTROLLERS, '*.java'))):
        s = open(f, encoding='utf-8').read()
        m = re.search(r'@RequestMapping\("([^"]+)"\)\s*(?:@\w+\s*)*public class', s)
        base = m.group(1) if m else ''
        for verb, path, name, params, body in _METHOD.findall(s):
            full = base + (path or '')
            ident = ('Actor' if 'Actor.of(u)' in body else 'userId' if 'u.getId()' in body
                     else 'token' if '{token}' in full else 'aucun')
            rows.append((full, verb.upper(), os.path.basename(f)[:-5], name, ident))
    return rows


if __name__ == '__main__':
    for row in endpoints():
        print('\t'.join(row))
