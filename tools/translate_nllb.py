"""Translate the app's texts with Meta's open NLLB-200 model (runs on GitHub Actions, CPU).

Usage: python tools/translate_nllb.py <app_code> <nllb_code> <strings_en.json> <out.json>
Keeps every existing translation in the app's assets/i18n/<app_code>.json; translates only missing
texts. Placeholders (%s, %d, %1$s…), line breaks, emoji and symbols are kept exactly: only the words
between them are translated.
"""
import json, os, re, sys

app_code, nllb_code, en_path, out_path = sys.argv[1:5]
en = json.load(open(en_path, encoding="utf-8"))
existing_path = f"app/src/main/assets/i18n/{app_code}.json"
have = json.load(open(existing_path, encoding="utf-8")) if os.path.exists(existing_path) else {}
todo = [s for s in en if s not in have]
print(app_code, "existing", len(have), "to translate", len(todo), flush=True)
if not todo:   # nothing new: no need to load the model
    json.dump({k: have[k] for k in en if k in have}, open(out_path, "w", encoding="utf-8"), ensure_ascii=False, indent=0)
    sys.exit(0)

# split into protected pieces and translatable text
SEP = re.compile(r"(%(?:\d+\$)?[-#+ 0,(]*\d*(?:\.\d+)?[sdf]|\n|[•·—–…→←✓✔⌫✋⚠️⭐🔒🔓🔐🙂🔢📱📏⏱️🌙🧭✨🛡️⏸️🔑👀🙈💡📋🏦🛒💬⚙️🧒✅⛔❗\U0001F300-\U0001FAFF☀-➿]+|\(\d+\)|(?<![A-Za-z])\d+(?:\.\d+)?\s?(?:ft|cm|s|min|h|%)?(?![A-Za-z0-9]))")

from transformers import AutoTokenizer, AutoModelForSeq2SeqLM
import torch
torch.set_num_threads(os.cpu_count() or 4)
name = "facebook/nllb-200-distilled-600M"
tok = AutoTokenizer.from_pretrained(name, src_lang="eng_Latn")
model = AutoModelForSeq2SeqLM.from_pretrained(name)
model.eval()

pieces, owners = [], []
plan = []
for s in todo:
    parts = SEP.split(s)
    p_out = []
    for p in parts:
        if p and re.search(r"[A-Za-z]{2}", p) and not SEP.fullmatch(p):
            lead = len(p) - len(p.lstrip()); trail = len(p) - len(p.rstrip())
            core = p.strip()
            p_out.append(("T", len(pieces), p[:lead], p[len(p) - trail:] if trail else ""))
            pieces.append(core)
        else:
            p_out.append(("K", p))
    plan.append(p_out)

uniq = sorted(set(pieces), key=len)
trans = {}
B = 24
for i in range(0, len(uniq), B):
    batch = uniq[i:i + B]
    enc = tok(batch, return_tensors="pt", padding=True, truncation=True, max_length=256)
    with torch.no_grad():
        gen = model.generate(**enc, forced_bos_token_id=tok.convert_tokens_to_ids(nllb_code),
                             max_new_tokens=256, num_beams=2)
    for src, t in zip(batch, tok.batch_decode(gen, skip_special_tokens=True)):
        trans[src] = t
    print(app_code, f"{min(i + B, len(uniq))}/{len(uniq)}", flush=True)

out = dict(have)
ph = re.compile(r"%(?:\d+\$)?[-#+ 0,(]*\d*(?:\.\d+)?[sdf]")
for s, p_out in zip(todo, plan):
    r = []
    for item in p_out:
        if item[0] == "K":
            r.append(item[1])
        else:
            _, idx, lead, trail = item
            r.append(lead + trans.get(pieces[idx], pieces[idx]) + trail)
    t = "".join(r)
    if sorted(ph.findall(t)) == sorted(ph.findall(s)):
        out[s] = t
json.dump(out, open(out_path, "w", encoding="utf-8"), ensure_ascii=False, indent=0)
print(app_code, "done", len(out), "/", len(en))
