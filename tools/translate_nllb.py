"""Translate the app's texts with Meta's open NLLB-200 model (runs on GitHub Actions, CPU).

Usage: python tools/translate_nllb.py <app_code> <nllb_code> <strings_en.json> <out.json>
   or: python tools/translate_nllb.py --all tools/languages.txt <strings_en.json>   (model loaded once)
Keeps every existing translation in the app's assets/i18n/<app_code>.json; translates only missing
texts. Placeholders (%s, %d, %1$s…), line breaks, emoji and symbols are kept exactly: only the words
between them are translated.
"""
import json, os, re, sys

SEP = re.compile(r"(%(?:\d+\$)?[-#+ 0,(]*\d*(?:\.\d+)?[sdf]|\n|[•·—–…→←✓✔⌫✋⚠️⭐🔒🔓🔐🙂🔢📱📏⏱️🌙🧭✨🛡️⏸️🔑👀🙈💡📋🏦🛒💬⚙️🧒✅⛔❗\U0001F300-\U0001FAFF☀-➿]+|\(\d+\)|(?<![A-Za-z])\d+(?:\.\d+)?\s?(?:ft|cm|s|min|h|%)?(?![A-Za-z0-9]))")
PH = re.compile(r"%(?:\d+\$)?[-#+ 0,(]*\d*(?:\.\d+)?[sdf]")
_model = None


def model():
    global _model
    if _model is None:
        from transformers import AutoTokenizer, AutoModelForSeq2SeqLM
        import torch
        torch.set_num_threads(os.cpu_count() or 4)
        name = "facebook/nllb-200-distilled-600M"
        tok = AutoTokenizer.from_pretrained(name, src_lang="eng_Latn")
        m = AutoModelForSeq2SeqLM.from_pretrained(name)
        m.eval()
        _model = (tok, m, torch)
    return _model


def translate(app_code, nllb_code, en, out_path):
    existing_path = f"app/src/main/assets/i18n/{app_code}.json"
    have = json.load(open(existing_path, encoding="utf-8")) if os.path.exists(existing_path) else {}
    todo = [s for s in en if s not in have]
    print(app_code, "existing", len(have), "to translate", len(todo), flush=True)
    out = {k: have[k] for k in en if k in have}      # texts no longer in the app are dropped
    if todo:
        tok, m, torch = model()
        pieces, plan = [], []
        for s in todo:
            p_out = []
            for p in SEP.split(s):
                if p and re.search(r"[A-Za-z]{2}", p) and not SEP.fullmatch(p):
                    lead = len(p) - len(p.lstrip()); trail = len(p) - len(p.rstrip())
                    p_out.append(("T", len(pieces), p[:lead], p[len(p) - trail:] if trail else ""))
                    pieces.append(p.strip())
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
                gen = m.generate(**enc, forced_bos_token_id=tok.convert_tokens_to_ids(nllb_code), max_new_tokens=256, num_beams=2)
            for src, t in zip(batch, tok.batch_decode(gen, skip_special_tokens=True)):
                trans[src] = t
        for s, p_out in zip(todo, plan):
            t = "".join(it[1] if it[0] == "K" else it[2] + trans.get(pieces[it[1]], pieces[it[1]]) + it[3] for it in p_out)
            # placeholders must survive; if not, keep the English text so it is not tried again every run
            out[s] = t if sorted(PH.findall(t)) == sorted(PH.findall(s)) else s
    json.dump(out, open(out_path, "w", encoding="utf-8"), ensure_ascii=False, indent=0)
    print(app_code, "done", len(out), "/", len(en), flush=True)


if __name__ == "__main__":
    if sys.argv[1] == "--all":
        en = json.load(open(sys.argv[3], encoding="utf-8"))
        for line in open(sys.argv[2], encoding="utf-8"):
            if line.strip():
                a, n = line.split()
                translate(a, n, en, f"app/src/main/assets/i18n/{a}.json")
    else:
        app_code, nllb_code, en_path, out_path = sys.argv[1:5]
        translate(app_code, nllb_code, json.load(open(en_path, encoding="utf-8")), out_path)
