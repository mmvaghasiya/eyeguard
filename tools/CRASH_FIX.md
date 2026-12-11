# Closing a crash issue after fixing it

Every Google Play crash or freeze gets its own GitHub issue (label `crash`), made by
`tools/crash_issues.py` every 6 hours. When a fix is pushed and built:

1. Find the version that carries the fix: the Build APK run for the fix commit has run number R,
   so versionCode = 100 + R and the app shows version 3.(100 + R).
2. Comment on the issue with this template, then close it as completed:

```
✅ **Fixed in version 3.<N>**

**What went wrong:** <one or two plain sentences>
**Fix:** <what changed> (commit <sha>)

### Timeline
| When (UTC) | What |
|---|---|
| <first detected, from the issue> | First detected |
| <commit time> | Fix pushed |
| <build finish time> | Version 3.<N> built and sent to Google Play (and the direct APK) |
| <now> | Closed |

If it happens again in 3.<N> or later, this issue reopens by itself.
<!-- fixed-in: <N> -->
```

`gh issue comment <num> --body-file c.md && gh issue close <num> --reason completed`
