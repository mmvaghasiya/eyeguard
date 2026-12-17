import re, glob, json, sys
files = [f for f in glob.glob('**/*.java', recursive=True) if not any(x in f for x in ('nn/', 'vision/', 'camera/', 'L.java', 'Legal.java', 'BootReceiver'))]
lit = r'"(?:[^"\\]|\\.)*"'
# fold "a" + "b" + "c" constant concatenations (across line breaks)
chain = re.compile(lit + r'(?:\s*\+\s*' + lit + r')*')
skip_keys = re.compile(r'^(id|mode|new|step|pos|lang|eyeguard.*|stats_.*|kEye|kFace|kMouth|faces|name|rules|limit|on|action|lockDelay|pause|breakEvery|breakSec|dark|people|everyone|speed|sensitivity|strict|requireFacing2|wantRunning|setupDone|pin|trialStart|maxSeen|paidUntil|updateCheckedAt|consentAt|versionCode|versionName|UTF-8|SHA-256|base\.apk|update\.apk|unknown|guard|m1|m3|m6|m12|eyeguard_license|.*\.nnm|nn-worker)$')
def jdecode(p):
    body = p[1:-1]
    r = re.sub(r'\\u([0-9a-fA-F]{4})', lambda m: chr(int(m.group(1), 16)), body)
    r = r.replace('\\n', '\n').replace('\\t', '\t').replace('\\"', '"').replace("\\'", "'").replace('\\\\', '\\')
    return r.encode('utf-16', 'surrogatepass').decode('utf-16')
def strip_comments(src):
    # removes // and /* */ comments but never inside a string or char literal
    out, i, n = [], 0, len(src)
    while i < n:
        c = src[i]
        if c in '"\'':
            j = i + 1
            while j < n and src[j] != c:
                j += 2 if src[j] == '\\' else 1
            out.append(src[i:j + 1]); i = j + 1
        elif src.startswith('//', i):
            j = src.find('\n', i); i = n if j < 0 else j
        elif src.startswith('/*', i):
            j = src.find('*/', i + 2); i = n if j < 0 else j + 2; out.append(' ')
        else:
            out.append(c); i += 1
    return ''.join(out)
out = {}
for f in files:
    src = open(f, encoding='utf-8').read()
    src = strip_comments(src)
    src = re.sub(r'@[\w.]+\("[^"]*"\)', '', src)   # annotations such as @SuppressLint("...")
    for m in chain.finditer(src):
        parts = re.findall(lit, m.group(0))
        s = ''.join(jdecode(p) for p in parts)
        if not re.search(r'[A-Za-z]{2}', s): continue
        if skip_keys.match(s): continue
        if re.match(r'^(https?:|mailto:|package:|com\.|android\.|i18n/|%s$)', s): continue
        if re.fullmatch(r'[a-z][A-Za-z0-9_\-:]*', s) or re.fullmatch(r'[\w.+\-]+/[\w.+\-]+', s): continue   # keys, mime types
        if s.strip().startswith(('market:', 'https:', 'http:')) or s in ('Content-Type', 'POST', 'GET'): continue
        if re.match(r'^[a-z_]*(\.[a-z_]+)+$', s) or s in ('clockpackage', 'deskclock', 'launcher', 'dialer', 'telecom', 'incallui'): continue
        if s.startswith('select:') or s in ('Eye Safe Kids',): pass
        out[s] = f
keys = sorted(out)
json.dump(keys, open(sys.argv[1], 'w', encoding='utf-8'), ensure_ascii=False, indent=0)
print(len(keys), 'strings,', sum(len(k) for k in keys), 'chars')
