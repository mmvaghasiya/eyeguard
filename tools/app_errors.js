// Turns error reports sent by phones (Firestore "errors") into GitHub issues, one per kind of error
// (label "app-error"), so the 6-hourly check fixes them like Play crash reports.
// Run by .github/workflows/vitals.yml when FIREBASE_SERVICE_ACCOUNT is set.
'use strict';
const admin = require('../server/functions/node_modules/firebase-admin');
const sa = JSON.parse(process.env.FIREBASE_SA);
admin.initializeApp({ credential: admin.credential.cert(sa), projectId: sa.project_id });
const db = admin.firestore();
const REPO = process.env.GITHUB_REPOSITORY || 'mmvaghasiya/eyeguard';
const H = { Authorization: 'Bearer ' + process.env.GH_TOKEN, Accept: 'application/vnd.github+json' };
const gh = (m, p, b) => fetch('https://api.github.com/repos/' + REPO + p, { method: m, headers: H, body: b ? JSON.stringify(b) : undefined }).then(r => r.json());

(async () => {
  const snap = await db.collection('errors').where('issue', '==', 0).limit(500).get();
  if (snap.empty) { console.log('No new app errors'); return; }
  const groups = {};
  snap.forEach(d => { const e = d.data(); (groups[e.sig] = groups[e.sig] || []).push({ ref: d.ref, e }); });
  await gh('POST', '/labels', { name: 'app-error', color: 'e99695', description: 'Error reported by the app on a phone' }).catch(() => {});
  const open = await gh('GET', '/issues?labels=app-error&state=all&per_page=100');
  for (const [sig, items] of Object.entries(groups)) {
    const e = items[0].e;
    const phones = new Set(items.map(x => x.e.did)).size;
    const versions = [...new Set(items.map(x => x.e.version))].join(', ');
    const models = [...new Set(items.map(x => x.e.model))].slice(0, 5).join(', ');
    const body = `<!-- app-error: ${sig} -->\n**${e.where}**: \`${e.first}\`\n\n- New reports: ${items.length} from ${phones} phone(s)\n- Versions: ${versions}\n- Phones: ${models}\n\n<details><summary>Stack</summary>\n\n\`\`\`\n${e.stack}\n\`\`\`\n</details>`;
    const found = Array.isArray(open) ? open.find(i => (i.body || '').includes('app-error: ' + sig)) : null;
    let num;
    if (!found) num = (await gh('POST', '/issues', { title: `[app-error] ${e.where}: ${e.first}`.slice(0, 120), body, labels: ['app-error'] })).number;
    else {
      num = found.number;
      await gh('POST', `/issues/${num}/comments`, { body: `${items.length} more report(s) from ${phones} phone(s), versions ${versions}.` });
      if (found.state === 'closed') await gh('PATCH', `/issues/${num}`, { state: 'open' });
    }
    const batch = db.batch();
    for (const x of items) batch.update(x.ref, { issue: num || -1 });
    await batch.commit();
    console.log('issue', num, sig, items.length);
  }
})().catch(e => { console.log('app error sync failed:', e.message); });
