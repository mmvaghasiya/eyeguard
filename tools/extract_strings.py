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
out = {}
for f in files:
    src = open(f, encoding='utf-8').read()
    src = re.sub(r'//[^\n]*', '', src)
    src = re.sub(r'/\*.*?\*/', '', src, flags=re.S)
    src = re.sub(r'@[\w.]+\("[^"]*"\)', '', src)   # annotations such as @SuppressLint("...")
    for m in chain.finditer(src):
        parts = re.findall(lit, m.group(0))
        s = ''.join(jdecode(p) for p in parts)
        if not re.search(r'[A-Za-z]{2}', s): continue
        if skip_keys.match(s): continue
        if re.match(r'^(https?:|mailto:|package:|com\.|android\.|i18n/|%s$)', s): continue
        if re.match(r'^[a-z_]+(\.[a-z_]+)+$', s): continue
        if s.startswith('select:') or s in ('Eye Safe Kids',): pass
        out[s] = f
keys = sorted(out)
json.dump(keys, open(sys.argv[1], 'w', encoding='utf-8'), ensure_ascii=False, indent=0)
print(len(keys), 'strings,', sum(len(k) for k in keys), 'chars')
