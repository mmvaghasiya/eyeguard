"""Builds the policy pages of the website (server/public) from the documents in play/."""
import os
import markdown

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PAGES = {"privacy": "privacy-policy.md", "terms": "terms-of-use.md", "refund": "refund-policy.md"}
T = """<!DOCTYPE html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>{title}</title><style>body{{margin:0;font:16px/1.6 system-ui,sans-serif;color:#10292c;background:#f3f7f7}}
main{{max-width:760px;margin:0 auto;background:#fff;padding:28px 24px 40px}}a{{color:#0f8a74}}table{{border-collapse:collapse}}
td,th{{border:1px solid #dbe6e7;padding:6px 12px;text-align:left}}nav{{max-width:760px;margin:0 auto;padding:14px 24px;font-size:14px}}</style></head>
<body><nav><a href="/">Eye Safe Kids</a> · <a href="/privacy">Privacy</a> · <a href="/terms">Terms</a> · <a href="/refund">Pricing &amp; refunds</a> · <a href="/contact">Contact</a></nav>
<main>{body}</main></body></html>"""

for name, src in PAGES.items():
    md = open(os.path.join(ROOT, "play", src), encoding="utf-8").read()
    html = markdown.markdown(md, extensions=["tables"])
    title = md.splitlines()[0].lstrip("# ").strip()
    open(os.path.join(ROOT, "server", "public", name + ".html"), "w", encoding="utf-8").write(T.format(title=title, body=html))

contact = """<h1>Contact us</h1>
<p>Email: <a href="mailto:support.scankar@gmail.com">support.scankar@gmail.com</a><br>We reply within 2 working days.</p>
<p>For a payment question, please include the phone ID shown in the app (Settings → Help) or the payment reference.</p>"""
open(os.path.join(ROOT, "server", "public", "contact.html"), "w", encoding="utf-8").write(T.format(title="Contact – Eye Safe Kids", body=contact))
print("ok")
