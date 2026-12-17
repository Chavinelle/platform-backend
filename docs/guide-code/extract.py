"""Extrait, fichier par fichier, ce qu'il faut pour documenter le code : rôle (commentaires), membres, champs, routes."""
import glob
import json
import os
import re
import sys

# dossier qui contient platform-backend et plateform-frontend (trois niveaux au-dessus de ce script)
ROOT = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', '..')).replace('\\', '/')
CACHE = os.path.join(os.path.dirname(os.path.abspath(__file__)), '.cache')
BACK = ROOT + '/platform-backend'
FRONT = ROOT + '/plateform-frontend'


def clean_doc(text):
    text = re.sub(r'^\s*\*\s?', '', text, flags=re.M)
    text = re.sub(r'\{@(?:code|link|value)\s+([^}]*)\}', r'\1', text)
    text = re.sub(r'</?(ul|ol|p|b|i|em|strong|code|br)\s*/?>', ' ', text)
    text = re.sub(r'<li>', '\n• ', text)
    text = re.sub(r'</li>', '', text)
    text = re.sub(r'@(param|return|throws)\b.*', '', text)
    lines = [' '.join(l.split()) for l in text.split('\n')]
    out, para = [], []
    for l in lines:
        if l.startswith('•'):
            if para: out.append(' '.join(para)); para = []
            out.append(l)
        elif not l:
            if para: out.append(' '.join(para)); para = []
        else:
            para.append(l)
    if para: out.append(' '.join(para))
    return '\n'.join(x for x in out if x.strip()).strip()


def doc_before(src, pos):
    """Javadoc /** */ juste avant pos (seules des annotations entre les deux)."""
    end = src.rfind('*/', 0, pos)
    if end < 0:
        return ''
    between = src[end + 2:pos]
    if re.sub(r'@[\w.]+(\((?:[^()]|\([^()]*\))*\))?|\s', '', between):
        return ''
    start = src.rfind('/**', 0, end)
    if start < 0:
        return ''
    return clean_doc(src[start + 3:end])


def line_comment_before(src, pos):
    """Commentaires // consécutifs juste au-dessus."""
    lines = src[:pos].rstrip().split('\n')
    got = []
    for l in reversed(lines):
        s = l.strip()
        if s.startswith('@'):
            continue
        if s.startswith('//'):
            text = s[2:].strip()
            if re.search(r'[=\-]{4,}', text):      # séparateur de section (« ===== Outils ===== ») : pas une description
                break
            got.insert(0, text)
        else:
            break
    return ' '.join(got)


def body_at(code, brace):
    """Corps entre l'accolade ouvrante donnée et sa fermante (code sans commentaires)."""
    if brace < 0 or brace >= len(code) or code[brace] != '{':
        return ''
    depth = 0
    for i in range(brace, min(len(code), brace + 20000)):
        if code[i] == '{':
            depth += 1
        elif code[i] == '}':
            depth -= 1
            if depth == 0:
                return code[brace + 1:i]
    return ''


def strip_comments_keep_len(src):
    src = re.sub(r'/\*.*?\*/', lambda m: re.sub(r'[^\n]', ' ', m.group(0)), src, flags=re.S)
    return re.sub(r'//[^\n]*', lambda m: ' ' * len(m.group(0)), src)


# ------------------------------------------------------------------ Java

TYPE_RE = re.compile(r'(?:public\s+|abstract\s+|final\s+)*(class|record|enum|interface)\s+(\w+)')
METHOD_RE = re.compile(
    r'\n( {4})(?! )((?:@[\w.]+(?:\((?:[^()]|\([^()]*\))*\))?\s+)*)'
    r'((?:public|protected|private|static|final|default|abstract|synchronized|\s)*)'
    r'([\w<>?,.\[\]\s]+?)\s+(\w+)\s*\(([^;{]*?)\)\s*(?:throws [\w., ]+)?\s*[{;]', re.S)


def java_file(path):
    src = open(path, encoding='utf-8').read()
    code = strip_comments_keep_len(src)
    m = TYPE_RE.search(code)
    info = {'path': path.replace(ROOT + '/', '').replace('\\', '/'), 'lang': 'java'}
    if not m:
        return info
    info['kind'], info['name'] = m.group(1), m.group(2)
    decl_start = code.rfind('\n', 0, m.start())
    # annotations de la classe
    header = code[:m.start()]
    ann_start = header.rfind(';') + 1
    info['annotations'] = re.findall(r'@(\w+)(?:\(([^)]*)\))?', code[ann_start:m.start()])
    info['doc'] = doc_before(src, ann_start + len(code[ann_start:m.start()]) - len(code[ann_start:m.start()].lstrip())) \
        or doc_before(src, m.start())
    if not info['doc']:
        info['doc'] = line_comment_before(src, m.start())
    # base path
    rm = re.search(r'@RequestMapping\("([^"]+)"\)', code[:m.end()])
    info['base'] = rm.group(1) if rm else ''
    # extends / implements
    tail = code[m.end():code.find('{', m.end())]
    info['extends'] = ' '.join(tail.split())
    body_start = code.find('{', m.end())

    if info['kind'] == 'record':
        params = code[m.end():body_start]
        pm = re.search(r'\((.*)\)', params, re.S)
        info['fields'] = record_fields(pm.group(1) if pm else '', src[m.end():body_start])
    if info['kind'] == 'enum':
        body = code[body_start + 1:]
        first = re.split(r';', body, maxsplit=1)[0]
        info['values'] = re.findall(r'\b([A-Z][A-Z0-9_]+)\b(?:\s*\(([^)]*)\))?', first)
    if info['kind'] == 'class' and any(a[0] == 'Entity' for a in info['annotations']):
        tm = re.search(r'@Table\(name\s*=\s*"([^"]+)"', code)
        info['table'] = tm.group(1) if tm else ''
        info['fields'] = entity_fields(code, src)
    # méthodes
    methods = []
    for mm in METHOD_RE.finditer(code, body_start):
        ret, name, params = ' '.join(mm.group(4).split()), mm.group(5), ' '.join(mm.group(6).split())
        if name in ('if', 'for', 'while', 'switch', 'catch', 'return', 'new', 'else', 'synchronized'):
            continue
        if ret in ('return', 'new', 'else', 'throw') or ret.endswith('.'):
            continue
        anns = re.findall(r'@(\w+)(?:\(([^)]*)\))?', mm.group(2))
        mods = mm.group(3).split()
        doc = doc_before(src, mm.start(2) if mm.group(2).strip() else mm.start(3)) or doc_before(src, mm.start(1) + 1)
        if not doc:
            doc = line_comment_before(src, mm.start(1) + len(mm.group(1)))
        route = ''
        for a, arg in anns:
            if a.endswith('Mapping') and a != 'RequestMapping':
                pv = re.search(r'"([^"]*)"', arg or '')
                route = a.replace('Mapping', '').upper() + ' ' + info['base'] + (pv.group(1) if pv else '')
        query = ''
        for a, arg in anns:
            if a == 'Query':
                query = ' '.join(re.sub(r'(value\s*=\s*|nativeQuery\s*=\s*\w+|,\s*$)', '', arg or '').replace('"', '').replace('+', ' ').split())
        if name == info['name'] and ret in ('public', 'private', 'protected', ''):
            continue
        brace = mm.end() - 1 if code[mm.end() - 1] == '{' else -1
        body = body_at(code, brace)
        # textes des erreurs levées (lus dans le source avec commentaires, aux mêmes positions)
        raw_body = src[brace + 1:brace + 1 + len(body)] if brace >= 0 else ''
        methods.append({'name': name, 'ret': ret, 'params': params, 'mods': mods, 'doc': doc,
                        'route': route, 'query': query, 'anns': [a for a, _ in anns],
                        'body': body[:6000], 'raw': raw_body[:6000]})
    # dédoublonnage (le motif peut prendre des déclarations imbriquées)
    seen, uniq = set(), []
    for x in methods:
        k = (x['name'], x['params'])
        if k not in seen:
            seen.add(k)
            uniq.append(x)
    info['methods'] = uniq
    # dépendances injectées (final ...)
    info['deps'] = re.findall(r'\n\s{4}private final ([\w<>,. ]+?) (\w+);', code)
    return info


def record_fields(params, raw):
    fields = []
    depth, cur = 0, ''
    for ch in params:
        if ch in '(<':
            depth += 1
        elif ch in ')>':
            depth -= 1
        if ch == ',' and depth == 0:
            fields.append(cur); cur = ''
        else:
            cur += ch
    if cur.strip():
        fields.append(cur)
    out = []
    for f in fields:
        anns = re.findall(r'@(\w+)(?:\(([^)]*)\))?', f)
        rest = re.sub(r'@\w+(\((?:[^()]|\([^()]*\))*\))?', '', f)
        parts = rest.split()
        if len(parts) >= 2:
            msgs = [re.search(r'message\s*=\s*"([^"]*)"', a or '') for _, a in anns]
            out.append({'name': parts[-1], 'type': ' '.join(parts[:-1]),
                        'rules': [a for a, _ in anns], 'messages': [x.group(1) for x in msgs if x]})
    return out


def entity_fields(code, src):
    out = []
    for fm in re.finditer(r'\n\s{4}((?:@[\w.]+(?:\((?:[^()]|\([^()]*\))*\))?\s*)*)private\s+([\w<>,. ]+?)\s+(\w+)\s*(=[^;]*)?;', code):
        anns = re.findall(r'@(\w+)', fm.group(1))
        comment = ''
        line_end = src.find('\n', fm.end())
        tail = src[fm.end():line_end]
        cm = re.search(r'//\s*(.*)', tail)
        if cm:
            comment = cm.group(1).strip()
        out.append({'name': fm.group(3), 'type': ' '.join(fm.group(2).split()), 'anns': anns,
                    'default': (fm.group(4) or '').lstrip('= ').strip(), 'comment': comment})
    return out


# ------------------------------------------------------------------ TypeScript / Angular

def ts_file(path):
    src = open(path, encoding='utf-8').read()
    info = {'path': path.replace(ROOT + '/', '').replace('\\', '/'), 'lang': 'ts'}
    cls = re.search(r'export (?:abstract )?(class|interface|type|const|function|enum) (\w+)', src)
    info['exports'] = re.findall(r'export (?:abstract )?(?:class|interface|type|const|function|enum) (\w+)', src)
    comp = re.search(r'@(Component|Injectable|Directive|Pipe)\(\{(.*?)\}\)\s*export class (\w+)', src, re.S)
    if comp:
        info['ng'] = comp.group(1)
        meta = comp.group(2)
        sel = re.search(r"selector:\s*'([^']+)'", meta)
        info['selector'] = sel.group(1) if sel else ''
        imps = re.search(r'imports:\s*\[([^\]]*)\]', meta)
        info['imports'] = [x.strip() for x in imps.group(1).split(',') if x.strip()] if imps else []
        info['inline_template'] = 'template:' in meta
        info['name'] = comp.group(3)
        info['doc'] = doc_before(src, src.rfind('@', 0, comp.start() + 1))
        if not info['doc']:
            info['doc'] = line_comment_before(src, comp.start())
    elif cls:
        info['name'] = cls.group(2)
        info['doc'] = doc_before(src, cls.start()) or line_comment_before(src, cls.start())
    else:
        info['name'] = os.path.basename(path)
        lead = re.match(r'\s*/\*\*(.*?)\*/', src, re.S)
        info['doc'] = clean_doc(lead.group(1)) if lead else ''
    if not info.get('doc'):
        lead = re.match(r'\s*(?:import[^;]*;\s*)*/\*\*(.*?)\*/', src, re.S)
        info['doc'] = clean_doc(lead.group(1)) if lead else ''
    # membres : signaux, entrées, sorties, méthodes
    members = []
    for mm in re.finditer(r'\n  (?:(?:readonly|private|protected|public|static|async|override)\s+)*(\w+)\s*(=\s*(signal|computed|input|output|model|inject|viewChild|toSignal|effect)\b[^;\n]*|\(([^)]*)\)\s*(?::\s*[^{\n]+)?\{)', src):
        name = mm.group(1)
        if name in ('constructor', 'if', 'for', 'switch', 'return', 'while'):
            if name != 'constructor':
                continue
        kind = mm.group(3) or 'méthode'
        doc = doc_before(src, mm.start() + 1) or line_comment_before(src, mm.start() + 1)
        body = ''
        if kind in ('méthode', 'computed', 'effect'):
            b = src.find('{', mm.start() + 1) if kind == 'méthode' else -1
            body = body_at(strip_comments_keep_len(src), b) if b >= 0 else mm.group(2) or ''
        members.append({'name': name, 'kind': kind, 'params': ' '.join((mm.group(4) or '').split()), 'doc': doc,
                        'body': body[:4000]})
    info['members'] = members
    # appels HTTP (services)
    info['http'] = [(v.upper(), ' '.join(u.split())) for v, u in
                    re.findall(r'this\.http\.(get|post|put|delete|patch)(?:<[^>]*>)?\(\s*(`[^`]*`|\'[^\']*\'|[\w.]+)', src)]
    # routes (app.routes.ts)
    info['routes'] = re.findall(r"path:\s*'([^']*)'", src)
    # interfaces / types : champs
    info['interfaces'] = []
    for im in re.finditer(r'export interface (\w+)[^{]*\{(.*?)\n\}', src, re.S):
        fields = re.findall(r'\n\s+(\w+)\??:\s*([^;\n]+);', im.group(2))
        info['interfaces'].append({'name': im.group(1), 'fields': fields,
                                   'doc': doc_before(src, im.start())})
    info['types'] = re.findall(r'export type (\w+)\s*=\s*([^;]+);', src)
    return info


def html_file(path):
    src = open(path, encoding='utf-8').read()
    text = lambda s: ' '.join(re.sub(r'<[^>]+>|\{\{.*?\}\}|@\w+[^{]*\{|\}', ' ', s).split())
    return {'path': path.replace(ROOT + '/', '').replace('\\', '/'), 'lang': 'html',
            'h1': [text(x) for x in re.findall(r'<h1[^>]*>(.*?)</h1>', src, re.S)][:2],
            'h2': [text(x) for x in re.findall(r'<h2[^>]*>(.*?)</h2>', src, re.S)][:12],
            'components': sorted(set(re.findall(r'<(app-[\w-]+)', src))),
            'forms': len(re.findall(r'<form', src)), 'buttons': len(re.findall(r'<button', src)),
            'controls': sorted(set(re.findall(r'@(if|for|switch|defer)\b', src))),
            'lines': src.count('\n') + 1}


def scss_file(path):
    src = open(path, encoding='utf-8').read()
    return {'path': path.replace(ROOT + '/', '').replace('\\', '/'), 'lang': 'scss',
            'rules': len(re.findall(r'\{', src)), 'media': len(re.findall(r'@media', src)),
            'lines': src.count('\n') + 1, 'doc': (re.match(r'\s*(?://|/\*)\s*([^\n*]+)', src) or [None, ''])[1].strip()}


def sql_file(path):
    src = open(path, encoding='utf-8', errors='replace').read()
    comments = [l.strip()[2:].strip() for l in src.splitlines() if l.strip().startswith('--')]
    return {'path': path.replace(ROOT + '/', '').replace('\\', '/'), 'lang': 'sql',
            'comments': comments[:6],
            'tables': re.findall(r'CREATE TABLE (?:IF NOT EXISTS )?(\w+)', src, re.I),
            'alters': sorted(set(re.findall(r'ALTER TABLE (\w+)', src, re.I))),
            'indexes': len(re.findall(r'CREATE (?:UNIQUE )?INDEX', src, re.I)),
            'functions': re.findall(r'CREATE (?:OR REPLACE )?FUNCTION (\w+)', src, re.I)}


def py_file(path):
    src = open(path, encoding='utf-8').read()
    doc = re.match(r'\s*(?:#[^\n]*\n)*\s*"""(.*?)"""', src, re.S)
    return {'path': path.replace(ROOT + '/', '').replace('\\', '/'), 'lang': 'py',
            'doc': doc.group(1).strip() if doc else '',
            'functions': [(n, d.strip() if d else '') for n, d in
                          re.findall(r'\ndef (\w+)\([^)]*\):\s*(?:"""(.*?)""")?', src, re.S)],
            'checks': len(re.findall(r"\bcheck\(", src)), 'lines': src.count('\n') + 1}


def main():
    files = []
    for p in sorted(glob.glob(BACK + '/src/main/java/**/*.java', recursive=True)):
        files.append(java_file(p.replace('\\', '/')))
    for p in sorted(glob.glob(BACK + '/src/test/java/**/*.java', recursive=True)):
        files.append(java_file(p.replace('\\', '/')))
    for p in sorted(glob.glob(BACK + '/src/main/resources/db/migration/*.sql')):
        files.append(sql_file(p.replace('\\', '/')))
    for p in sorted(glob.glob(BACK + '/tests-e2e/*.py')) + sorted(glob.glob(BACK + '/docs/*.py')):
        files.append(py_file(p.replace('\\', '/')))
    for p in sorted(glob.glob(FRONT + '/src/**/*.ts', recursive=True)):
        if not p.endswith('.spec.ts'):
            files.append(ts_file(p.replace('\\', '/')))
    for p in sorted(glob.glob(FRONT + '/src/**/*.html', recursive=True)):
        files.append(html_file(p.replace('\\', '/')))
    for p in sorted(glob.glob(FRONT + '/src/**/*.scss', recursive=True)):
        files.append(scss_file(p.replace('\\', '/')))
    os.makedirs(CACHE, exist_ok=True)
    json.dump(files, open(os.path.join(CACHE, 'files.json'), 'w', encoding='utf-8'),
              ensure_ascii=False, indent=1)
    # couverture
    by = {}
    for f in files:
        key = f['lang'] if f['lang'] != 'java' else 'java:' + f['path'].split('/platform/')[1].split('/')[0]
        tot, withdoc = by.get(key, (0, 0))
        by[key] = (tot + 1, withdoc + (1 if f.get('doc') or f.get('comments') else 0))
    for k, (t, d) in sorted(by.items()):
        print(f'{k:22} {t:4} fichiers, {d:4} avec description')
    print('total', len(files))


if __name__ == '__main__':
    main()
