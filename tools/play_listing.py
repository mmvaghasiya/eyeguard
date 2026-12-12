"""Uploads the store listing texts (all languages) and the translated screenshots to Google Play.

Run by .github/workflows/listing.yml with the Play service account. One edit, committed at the end
(Play then reviews the changes). English keeps its current screenshots, icon and feature graphic.
"""
import json
import os
import sys

from google.oauth2 import service_account
from googleapiclient.discovery import build
from googleapiclient.errors import HttpError
from googleapiclient.http import MediaFileUpload

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(ROOT, "play"))
from listings import L, full_en  # noqa: E402

PKG = "com.eyesafekids.app"
ALT = {"gu-IN": ["gu"], "bn-BD": ["bn"], "ar": ["ar-SA"], "th": ["th-TH"], "vi": ["vi-VN"], "id": ["id-ID", "in"]}

creds = service_account.Credentials.from_service_account_info(
    json.loads(os.environ["PLAY_JSON"]), scopes=["https://www.googleapis.com/auth/androidpublisher"])
api = build("androidpublisher", "v3", credentials=creds, cache_discovery=False)
ed = api.edits()
edit = ed.insert(packageName=PKG, body={}).execute()["id"]
done, failed = [], []

for loc, v in L.items():
    body = {"title": v["title"], "shortDescription": v["short"], "fullDescription": v["full"] or full_en()}
    used = None
    for code in [loc] + ALT.get(loc, []):
        try:
            ed.listings().update(packageName=PKG, editId=edit, language=code, body=dict(body, language=code)).execute()
            used = code
            break
        except HttpError as e:
            last = str(e)[:200]
    if not used:
        failed.append(f"{loc}: {last}")
        continue
    shots = os.path.join(ROOT, "play", "screenshots", loc)
    if loc != "en-US" and os.path.isdir(shots):
        ed.images().deleteall(packageName=PKG, editId=edit, language=used, imageType="phoneScreenshots").execute()
        for i in range(1, 9):
            f = os.path.join(shots, f"phone-{i}.jpg")
            if os.path.exists(f):
                ed.images().upload(packageName=PKG, editId=edit, language=used, imageType="phoneScreenshots",
                                   media_body=MediaFileUpload(f, mimetype="image/jpeg")).execute()
    done.append(used)

ed.commit(packageName=PKG, editId=edit).execute()
print("Updated:", ", ".join(done))
if failed:
    print("Not updated:\n" + "\n".join(failed))
