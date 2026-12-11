"""Keeps one GitHub issue per Google Play crash/ANR, so every error has its own history.

Run by .github/workflows/vitals.yml after tools/play_vitals.py has written issues.json.

- New crash in Play            -> new issue, label "crash", with a Timeline section.
- Crash still open             -> details refreshed, "Last seen" updated.
- Crash closed as fixed in version N (comment marker <!-- fixed-in: N -->)
  and Play shows it again in a version >= N after the close -> reopened with a comment.

Closing is done by the fixer (Claude's scheduled check): it comments with the cause, the fix,
the commit, the version and the timeline, adds <!-- fixed-in: N -->, and closes the issue.
"""
import datetime as dt
import json
import os
import re
import sys

import requests

REPO = os.environ.get("GITHUB_REPOSITORY", "mmvaghasiya/eyeguard")
API = f"https://api.github.com/repos/{REPO}"
H = {"Authorization": f"Bearer {os.environ['GH_TOKEN']}", "Accept": "application/vnd.github+json"}
LABEL = "crash"


def gh(method, path, **kw):
    r = requests.request(method, API + path, headers=H, timeout=30, **kw)
    if r.status_code >= 400 and not (method == "POST" and path == "/labels" and r.status_code == 422):
        print(f"GitHub {method} {path}: {r.status_code} {r.text[:300]}", file=sys.stderr)
    return r


def ver(v):
    try:
        return int(v.get("versionCode", 0))
    except (AttributeError, ValueError):
        return 0


def ts(s):
    if not s:
        return None
    return dt.datetime.strptime(s[:19], "%Y-%m-%dT%H:%M:%S")


def body_for(it, first_detected):
    pid = it["name"].split("/")[-1]
    ex = it.get("_example") or {}
    fv, lv = ver(it.get("firstAppVersion")), ver(it.get("lastAppVersion"))
    lines = [
        f"<!-- play-issue: {pid} -->",
        f"**{it.get('type', '?')}** in `{it.get('location', '')}`",
        "",
        f"- Cause: {it.get('cause', '')}",
        f"- Reports: {it.get('errorReportCount', '?')} · users: {it.get('distinctUsers', '?')}",
        f"- Versions: 3.{fv} to 3.{lv}" if fv else "- Versions: ?",
        f"- Example phone: {ex.get('device', '?')} · Android API {ex.get('api', '?')}" if ex else "",
        "",
        "### Timeline",
        "| When | What |",
        "|---|---|",
        f"| {first_detected} | First detected by the crash tracker (version 3.{fv}) |",
        f"| {(it.get('lastErrorReportTime') or '')[:16].replace('T', ' ')} UTC | Last seen in Play (version 3.{lv}) |",
        "",
        "_Updated automatically every 6 hours. When fixed, the fix is described in a comment and this issue is closed._",
    ]
    if ex.get("trace"):
        lines += ["", "<details><summary>Stack trace</summary>", "", "```", ex["trace"], "```", "</details>"]
    return "\n".join(l for l in lines if l is not None)


def main():
    try:
        issues = json.load(open("issues.json"))
    except FileNotFoundError:
        print("no issues.json; nothing to sync")
        return
    gh("POST", "/labels", json={"name": LABEL, "color": "d73a4a", "description": "Crash or freeze from Google Play"})

    known = {}
    page = 1
    while True:
        r = gh("GET", "/issues", params={"labels": LABEL, "state": "all", "per_page": 100, "page": page})
        batch = r.json() if r.status_code == 200 else []
        for i in batch:
            m = re.search(r"play-issue: (\S+) -->", i.get("body") or "")
            if m:
                known[m.group(1)] = i
        if len(batch) < 100:
            break
        page += 1

    now = dt.datetime.utcnow().strftime("%Y-%m-%d %H:%M UTC")
    for it in issues:
        pid = it["name"].split("/")[-1]
        title = f"[crash] {it.get('type', '?')}: {(it.get('cause') or '')[:60]} @ {(it.get('location') or '')[:60]}"
        gi = known.get(pid)
        if not gi:
            r = gh("POST", "/issues", json={"title": title, "body": body_for(it, now), "labels": [LABEL]})
            print("created", r.json().get("number"), title)
            continue
        m = re.search(r"\| ([^|]+) \| First detected", gi.get("body") or "")
        first = m.group(1).strip() if m else now
        if gi["state"] == "open":
            gh("PATCH", f"/issues/{gi['number']}", json={"body": body_for(it, first)})
            continue
        # Closed: reopen only if it happened again in the fixed version or later, after it was closed.
        fixed_in = 0
        for c in gh("GET", f"/issues/{gi['number']}/comments", params={"per_page": 100}).json():
            m = re.search(r"fixed-in: (\d+)", c.get("body") or "")
            if m:
                fixed_in = int(m.group(1))
        last_ver = ver(it.get("lastAppVersion"))
        last_t, closed_t = ts(it.get("lastErrorReportTime")), ts(gi.get("closed_at"))
        if fixed_in and last_ver >= fixed_in and last_t and closed_t and last_t > closed_t:
            gh("PATCH", f"/issues/{gi['number']}", json={"state": "open", "body": body_for(it, first)})
            gh("POST", f"/issues/{gi['number']}/comments", json={"body":
                f"🔁 **Came back** on {last_t:%Y-%m-%d %H:%M} UTC in version 3.{last_ver} "
                f"(it was marked fixed in 3.{fixed_in}). Reopened {now}."})
            print("reopened", gi["number"])


if __name__ == "__main__":
    try:
        main()
    except Exception as e:
        print(f"crash issue sync error: {e}")
