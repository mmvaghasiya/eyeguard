"""Reads Google Play crash and freeze (ANR) reports for Eye Safe Kids and prints a Markdown summary.

Used by .github/workflows/vitals.yml every 6 hours; the summary goes to the 'Crash & error report'
issue, where Claude's scheduled check reads it. Needs the Google Play Developer Reporting API enabled
and the service account allowed to view app information in Play Console.
"""
import datetime as dt
import json
import os
import sys

from google.auth.transport.requests import AuthorizedSession
from google.oauth2 import service_account

PKG = "com.eyesafekids.app"
BASE = "https://playdeveloperreporting.googleapis.com/v1beta1"


def main():
    info = json.loads(os.environ["PLAY_JSON"])
    creds = service_account.Credentials.from_service_account_info(
        info, scopes=["https://www.googleapis.com/auth/playdeveloperreporting"])
    s = AuthorizedSession(creds)
    now = dt.datetime.utcnow()
    out = [f"_Updated {now:%Y-%m-%d %H:%M} UTC · last 14 days · Google Play crash and ANR reports_", ""]

    r = s.get(f"{BASE}/apps/{PKG}/errorIssues:search", params={
        "interval.startTime.year": (now - dt.timedelta(days=14)).year,
        "interval.startTime.month": (now - dt.timedelta(days=14)).month,
        "interval.startTime.day": (now - dt.timedelta(days=14)).day,
        "interval.endTime.year": now.year,
        "interval.endTime.month": now.month,
        "interval.endTime.day": now.day,
        "pageSize": 50})
    if r.status_code != 200:
        out += ["**Could not read Play reports**", "", f"HTTP {r.status_code}: `{r.text[:600]}`", "",
                "Fix: enable *Google Play Developer Reporting API* in the Google Cloud project, and in Play Console → "
                "Users and permissions give the service account *View app information*."]
        print("\n".join(out))
        return
    issues = r.json().get("errorIssues", [])
    with open("issues.json", "w") as f:  # one GitHub issue per crash is kept by tools/crash_issues.py
        json.dump(issues, f)
    if not issues:
        out.append("✅ **No crashes or ANRs reported.**")
        print("\n".join(out))
        return
    out.append(f"⚠️ **{len(issues)} issue(s)**")
    out.append("")
    for it in issues:
        out.append(f"### {it.get('type', '?')}: {it.get('cause', '')}")
        out.append(f"- where: `{it.get('location', '')}`")
        out.append(f"- reports: {it.get('errorReportCount', '?')} · users: {it.get('distinctUsers', '?')} · "
                   f"versions: {it.get('firstAppVersion', {}).get('versionCode', '?')}–{it.get('lastAppVersion', {}).get('versionCode', '?')} · "
                   f"last: {it.get('lastErrorReportTime', '')}")
        rr = s.get(f"{BASE}/apps/{PKG}/errorReports:search", params={
            "filter": f"errorIssueId = {it['name'].split('/')[-1]}", "pageSize": 1})
        if rr.status_code == 200:
            reps = rr.json().get("errorReports", [])
            if reps:
                txt = reps[0].get("reportText", "")
                dev = reps[0].get("deviceModel", {}).get("marketingName", "")
                osv = reps[0].get("osVersion", {}).get("apiLevel", "")
                out.append(f"- example device: {dev} · API {osv}")
                out.append("```")
                out.append("\n".join(txt.splitlines()[:40]))
                out.append("```")
                it["_example"] = {"device": dev, "api": osv, "trace": "\n".join(txt.splitlines()[:60])}
        out.append("")
    with open("issues.json", "w") as f:
        json.dump(issues, f)
    print("\n".join(out))


if __name__ == "__main__":
    try:
        main()
    except Exception as e:  # report the failure instead of failing silently
        print(f"**Vitals script error:** `{e}`")
        sys.exit(0)
